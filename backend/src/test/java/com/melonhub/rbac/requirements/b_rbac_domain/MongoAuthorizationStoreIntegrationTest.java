package com.melonhub.rbac.requirements.b_rbac_domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.melonhub.rbac.controller.ConsoleIdentityController;
import com.melonhub.rbac.controller.IdentityController;
import com.melonhub.rbac.dao.MongoApplicationKeyAuthenticator;
import com.melonhub.rbac.dao.MongoAuthorizationStore;
import com.melonhub.rbac.dao.MongoCourseAuditStore;
import com.melonhub.rbac.dao.MongoIdentityDirectoryStore;
import com.melonhub.rbac.dao.MongoIdentitySessionStore;
import com.melonhub.rbac.dao.MongoManagementStore;
import com.melonhub.rbac.dto.AuthorizationContracts.GovernanceKind;
import com.melonhub.rbac.dto.AuthorizationContracts.GovernanceStatus;
import com.melonhub.rbac.entity.ApplicationApi;
import com.melonhub.rbac.entity.ApplicationPermission;
import com.melonhub.rbac.entity.ConsoleOperatorScope;
import com.melonhub.rbac.entity.GlobalRole;
import com.melonhub.rbac.entity.GlobalRoleGovernance;
import com.melonhub.rbac.entity.GlobalRoleGrant;
import com.melonhub.rbac.exception.ApiException;
import com.melonhub.rbac.exception.ApiErrors;
import com.melonhub.rbac.identity.IdentityTokenService;
import com.melonhub.rbac.security.Credentials;
import com.melonhub.rbac.service.ApiCatalogService;
import com.melonhub.rbac.service.AuthorizationService;
import com.melonhub.rbac.service.ConsoleIdentityService;
import com.melonhub.rbac.service.IdentityProtocolService;
import com.melonhub.rbac.service.port.RbacUseCase;
import com.melonhub.rbac.service.port.WebhookUseCase;
import com.mongodb.ConnectionString;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.bson.Document;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.data.mongodb.MongoTransactionManager;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.SimpleMongoClientDatabaseFactory;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import jakarta.validation.Validator;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionTemplate;

/** 使用本机独立副本集验证授权索引、事务回滚、数据隔离和到期判断。 */
@EnabledIfEnvironmentVariable(named = "MELONHUB_MONGODB_TEST_URI", matches = ".+")
class MongoAuthorizationStoreIntegrationTest {
    private String database;
    private MongoClient client;
    private MongoAuthorizationStore store;
    private MongoIdentitySessionStore sessions;
    private MongoIdentityDirectoryStore directory;
    private MongoCourseAuditStore audits;
    private MongoApplicationKeyAuthenticator keys;
    private MongoTemplate mongo;
    private MongoTransactionManager transactions;
    private TransactionTemplate transaction;

    @BeforeEach
    void prepareMongo() {
        var connection = new ConnectionString(System.getenv("MELONHUB_MONGODB_TEST_URI"));
        assertThat(connection.getHosts()).singleElement().asString().matches("127\\.0\\.0\\.1:[0-9]+");
        assertThat(connection.getRequiredReplicaSetName()).isNotBlank();
        database = "melonhub_authorization_test_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        client = MongoClients.create(connection);
        var factory = new SimpleMongoClientDatabaseFactory(client, database);
        mongo = new MongoTemplate(factory);
        transactions = new MongoTransactionManager(factory);
        transaction = new TransactionTemplate(transactions);
        store = new MongoAuthorizationStore(mongo);
        sessions = new MongoIdentitySessionStore(mongo);
        directory = new MongoIdentityDirectoryStore(mongo);
        audits = new MongoCourseAuditStore(mongo, store, sessions);
        keys = new MongoApplicationKeyAuthenticator(mongo, store);
        mongo.insert(new Document("_id", 1L).append("code", "course-project-management").append("enabled", true), "applications");
        mongo.insert(new Document("_id", 2L).append("code", "another-application").append("enabled", true), "applications");
        mongo.insert(new Document("_id", 3L).append("code", "melonhub-console").append("enabled", true), "applications");
        mongo.insert(new Document("_id", 1L).append("externalId", "operator").append("name", "操作员").append("enabled", true), "users");
        mongo.insert(new Document("_id", 2L).append("enabled", false), "users");
        mongo.insert(new Document("_id", 1L).append("code", "org").append("name", "总公司"), "departments");
        mongo.insert(new Document("_id", 2L).append("code", "course").append("name", "学生课程管理部").append("parentId", 1L), "departments");
        mongo.insert(new Document("_id", 1L).append("userId", 1L).append("departmentId", 1L), "memberships");
        mongo.insert(new Document("_id", 2L).append("userId", 2L).append("departmentId", 1L), "memberships");
        mongo.insert(new Document("_id", 9L).append("code", "teacher").append("name", "教师")
                .append("enabled", true).append("permissionIds", List.of()).append("parentIds", List.of()), "roles");
        store.initialize();
        sessions.initialize();
        directory.initialize();
        audits.initialize();
        keys.initialize();
    }

    @AfterEach
    void closeMongo() {
        if (client != null) {
            try {
                client.getDatabase(database).drop();
            } finally {
                client.close();
            }
        }
    }

    @Test
    void persistsRoleGrantsAndScopesWithEnabledUserAndExpiryChecks() {
        long role = transaction.execute(status -> {
            store.lockConfiguration();
            var entry = new GlobalRole();
            entry.configure("student", "学生", "", true, Set.of(), Set.of());
            store.save(entry, true);
            assertThat(entry.id()).isEqualTo(10L);
            var eligible = new GlobalRoleGrant(1L, entry.id());
            eligible.grant("fixture", null);
            var expired = new GlobalRoleGrant(1L, 9L);
            expired.grant("fixture", Instant.now().minusSeconds(900));
            var disabled = new GlobalRoleGrant(2L, entry.id());
            disabled.grant("fixture", null);
            store.saveNewBatch(List.of(eligible, expired, disabled));
            store.saveConsoleScope(1L, ConsoleOperatorScope.Kind.APPLICATION, null, 2L);
            store.saveAuditDepartments(1L, 2L, Set.of(12L, 10L));
            return entry.id();
        });
        assertThat(store.grant(1L, role)).isPresent();
        assertThat(store.grants(1L)).hasSize(2);
        assertThat(store.activeRoleIds(Set.of(1L, 2L, 999L))).containsOnlyKeys(1L);
        assertThat(store.activeRoleIds(Set.of(1L)).get(1L)).containsExactly(role);
        assertThat(store.activeGrants(1L, Instant.now())).singleElement().satisfies(grant -> assertThat(grant.roleId()).isEqualTo(role));
        assertThat(store.activeGrants(2L, Instant.now())).isEmpty();
        assertThat(store.auditDepartments(1L, 2L)).containsExactly(10L, 12L);
        assertThat(store.auditDepartments(1L, 1L)).isEmpty();
        assertThat(store.consoleScope(1L).orElseThrow().applicationId()).isEqualTo(2L);
    }

    @Test
    void rollsBackChangesAndRejectsDeletionOfReferencedPermission() {
        assertThatThrownBy(() -> store.save(new GlobalRole(), true)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
            store.lockConfiguration();
            addPermission(null, "course.login", ApplicationPermission.Kind.LOGIN);
            throw new IllegalStateException("rollback test");
        })).hasMessage("rollback test");
        assertThat(store.permissions(1L)).isEmpty();

        long root = transaction.execute(status -> {
            store.lockConfiguration();
            var login = addPermission(null, "course.login", ApplicationPermission.Kind.LOGIN);
            addPermission(login.id(), "course.page", ApplicationPermission.Kind.PAGE);
            return login.id();
        });
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
            store.lockConfiguration();
            store.delete(store.permission(1L, "course.login").orElseThrow());
        })).isInstanceOf(ApiException.class);
        assertThat(store.permissions(Set.of(root))).hasSize(1);
        assertThat(store.permissions(1L)).hasSize(2);
    }

    @Test
    void checksGovernanceScopeAndApiVersionOnMongo() {
        long operationId = transaction.execute(status -> {
            store.lockConfiguration();
            var operation = new ApplicationApi(1L, "createTerm");
            operation.configure("新增学期", "POST", "/terms", "/terms", true);
            operation.setAuthorityCode("TC");
            store.save(operation, true);
            var teacher = store.role(9L).orElseThrow();
            store.save(new GlobalRoleGovernance(GovernanceKind.REQUEST, 1L, teacher, Set.of(1L, 2L), 1L,
                    "验收申请", null, null, "fixture"), true);
            return operation.id();
        });
        assertThat(store.operation(2L, operationId)).isEmpty();
        assertThat(store.governanceCases(GovernanceStatus.PENDING, Set.of(1L), 1, 10).total()).isZero();
        assertThat(store.governanceCases(GovernanceStatus.PENDING, Set.of(1L, 2L), 1, 10).total()).isEqualTo(1);
        var stale = store.operation(1L, operationId).orElseThrow();
        transaction.executeWithoutResult(status -> {
            store.lockConfiguration();
            var operation = store.operation(1L, "createTerm").orElseThrow();
            operation.setAuthorityCode(null);
            store.save(operation, false);
            assertThat(operation.version()).isEqualTo(1L);
        });
        assertThat(store.operation(1L, operationId).orElseThrow().authorityCode()).isNull();
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
            store.lockConfiguration();
            store.save(stale, false);
        })).isInstanceOf(ApiException.class);
    }

    @Test
    void consoleHttpLoginAndPasswordChangeUseMongoTokensAndAuthorization() throws Exception {
        var mapper = new ObjectMapper().findAndRegisterModules();
        var passwords = new BCryptPasswordEncoder(4);
        var oldPassword = "Fixture-Initial-Password";
        transaction.executeWithoutResult(status -> {
            store.lockConfiguration();
            var login = new ApplicationPermission(3L);
            login.configure(null, "console.login", "控制台登录", ApplicationPermission.Kind.LOGIN, null, 0, true);
            store.save(login, true);
            var function = new ApplicationPermission(3L);
            function.configure(login.id(), "domain.view", "查看授权", ApplicationPermission.Kind.PAGE, null, 1, true);
            store.save(function, true);
            var role = new GlobalRole();
            role.configure("console.viewer", "控制台查看", "", true, Set.of(), Set.of(function.id()));
            store.save(role, true);
            var grant = new GlobalRoleGrant(1L, role.id());
            grant.grant("fixture", null);
            store.save(grant, true);
            store.saveConsoleScope(1L, ConsoleOperatorScope.Kind.PLATFORM, null, null);
            sessions.upsertCredential(1L, "operator", passwords.encode(oldPassword));
        });
        var audits = mock(RbacUseCase.class);
        var authorization = new AuthorizationService(store, directory, sessions, null, audits, null, null, mapper, transactions);
        var identity = new ConsoleIdentityService(sessions, store, authorization,
                new IdentityTokenService(Credentials.token(), "mongo-fixture", 1800), passwords, audits);
        var mvc = MockMvcBuilders.standaloneSetup(new ConsoleIdentityController(transactional(identity), authorization))
                .setControllerAdvice(new ApiErrors()).build();

        String oldLogin = mapper.writeValueAsString(java.util.Map.of("username", "operator", "password", oldPassword));
        String response = mvc.perform(post("/api/auth/console/login").contentType(MediaType.APPLICATION_JSON).content(oldLogin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String bearer = "Bearer " + mapper.readTree(response).get("accessToken").asText();
        mvc.perform(get("/api/auth/console/me").header("Authorization", bearer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.functions[0]").value("domain.view")).andExpect(jsonPath("$.allApplications").value(true));
        String nextPassword = "Fixture-Replacement-Password";
        mvc.perform(put("/api/auth/console/password").header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(java.util.Map.of("currentPassword", oldPassword, "newPassword", nextPassword))))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/auth/console/me").header("Authorization", bearer)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/console/login").contentType(MediaType.APPLICATION_JSON).content(oldLogin))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/console/login").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(java.util.Map.of("username", "operator", "password", nextPassword))))
                .andExpect(status().isOk());
    }

    @Test
    void enrollmentOfSecondFactorRevokesAllAudiencesAndRejectsStepReuse() {
        transaction.executeWithoutResult(status -> {
            sessions.upsertCredential(1L, "operator", "fixture-hash");
            var credential = sessions.credential("operator").orElseThrow();
            assertThat(sessions.createSession("token-fixture-1", credential, "one", Instant.now().plusSeconds(600))).isTrue();
            assertThat(sessions.createSession("token-fixture-2", credential, "two", Instant.now().plusSeconds(600))).isTrue();
            assertThat(sessions.setIdentityMfaPending(1L, "fixture-totp-secret")).isTrue();
            assertThat(sessions.confirmIdentityMfa(1L, "fixture-totp-secret", 9L, Instant.now())).isTrue();
            assertThat(sessions.createSession("token-fixture-3", credential, "one", Instant.now().plusSeconds(600))).isFalse();
            assertThat(sessions.consumeIdentityMfaStep(1L, "fixture-hash", "fixture-totp-secret", 10L)).isTrue();
            assertThat(sessions.consumeIdentityMfaStep(1L, "fixture-hash", "fixture-totp-secret", 10L)).isFalse();
        });
        assertThat(sessions.activeSession("token-fixture-1", Instant.now())).isFalse();
        assertThat(sessions.activeSession("token-fixture-2", Instant.now())).isFalse();
    }

    @Test
    void courseHttpUsesMongoForLoginPermissionsAndDirectory() throws Exception {
        var mapper = new ObjectMapper().findAndRegisterModules();
        var passwords = new BCryptPasswordEncoder(4);
        var coursePassword = "Fixture-Course-Password";
        long mappingId = transaction.execute(status -> {
            store.lockConfiguration();
            var login = addPermission(null, "course.login", ApplicationPermission.Kind.LOGIN);
            var org = addPermission(login.id(), "ORG_VIEW", ApplicationPermission.Kind.PAGE);
            var menu = addPermission(login.id(), "MTR", ApplicationPermission.Kind.MENU);
            var create = addPermission(login.id(), "TC", ApplicationPermission.Kind.PAGE);
            var teacher = store.role(9L).orElseThrow();
            teacher.configure(teacher.code(), teacher.name(), "", true, Set.of(), Set.of(org.id(), menu.id(), create.id()));
            store.save(teacher, false);
            var role = new GlobalRoleGrant(1L, teacher.id());
            role.grant("fixture", null);
            store.save(role, true);
            var api = new ApplicationApi(1L, "createTerm");
            api.configure("新增学期", "POST", "/terms", "/terms", true);
            api.setAuthorityCode("TC");
            api.replacePermissions(Set.of(create.id()));
            store.save(api, true);
            sessions.upsertCredential(1L, "operator", passwords.encode(coursePassword));
            return api.id();
        });
        var authorization = new AuthorizationService(store, directory, sessions, null, null, null, null, mapper, transactions);
        var catalog = new ApiCatalogService(store, null, authorization, null, null, null);
        var protocol = new IdentityProtocolService(null, sessions, directory, audits, store, authorization, catalog,
                new IdentityTokenService(Credentials.token(), "mongo-course-fixture", 1800), mapper, null, null, passwords, true);
        var mvc = MockMvcBuilders.standaloneSetup(new IdentityController(transactional(protocol)))
                .setControllerAdvice(new ApiErrors()).build();
        String courseLogin = mapper.writeValueAsString(java.util.Map.of("username", "operator", "password", coursePassword,
                "systems", List.of("course-project-management")));
        String response = mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(courseLogin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String courseToken = "Bearer " + mapper.readTree(response).get("accessToken").asText();
        mvc.perform(get("/auth/me").header("Authorization", courseToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.roles[0]").value("teacher")).andExpect(jsonPath("$.permissions[0]").value("MTR"));
        mvc.perform(get("/auth/departments").header("Authorization", courseToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].hasChildren").value(true));
        mvc.perform(get("/auth/departments/1/users").header("Authorization", courseToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.items[0].userId").value("operator"));
        mvc.perform(get("/auth/api-permissions/TC").header("Authorization", courseToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.allowed").value(true));
        transaction.executeWithoutResult(status -> {
            store.lockConfiguration();
            var operation = store.operation(1L, mappingId).orElseThrow();
            operation.replacePermissions(Set.of());
            store.save(operation, false);
        });
        mvc.perform(get("/auth/api-permissions/TC").header("Authorization", courseToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.allowed").value(false));
        mvc.perform(get("/auth/me").header("Authorization", courseToken).header("X-MelonHub-Application", "another-application"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void courseHttpAuditRequiresApplicationKeyAndDepartmentScopeAndIsIdempotent() throws Exception {
        var mapper = new ObjectMapper().findAndRegisterModules();
        var passwords = new BCryptPasswordEncoder(4);
        var coursePassword = "Fixture-Course-Password";
        var applicationKey = Credentials.apiKey();
        mongo.insert(new Document("_id", 1L).append("applicationId", 1L).append("keyHash", Credentials.hash(applicationKey)), "applicationKeys");
        transaction.executeWithoutResult(status -> {
            store.lockConfiguration();
            var login = addPermission(null, "course.login", ApplicationPermission.Kind.LOGIN);
            var audit = addPermission(login.id(), "AV", ApplicationPermission.Kind.PAGE);
            var teacher = store.role(9L).orElseThrow();
            teacher.configure(teacher.code(), teacher.name(), "", true, Set.of(), Set.of(audit.id()));
            store.save(teacher, false);
            var grant = new GlobalRoleGrant(1L, teacher.id());
            grant.grant("fixture", null);
            store.save(grant, true);
            var api = new ApplicationApi(1L, "listAuditLogs");
            api.configure("查询课程审计", "GET", "/audit-logs", "/audit-logs", true);
            api.setAuthorityCode("AV");
            api.replacePermissions(Set.of(audit.id()));
            store.save(api, true);
            sessions.upsertCredential(1L, "operator", passwords.encode(coursePassword));
        });
        var authorization = new AuthorizationService(store, directory, sessions, null, null, null, null, mapper, transactions);
        var catalog = new ApiCatalogService(store, null, authorization, null, null, null);
        var protocol = new IdentityProtocolService(null, sessions, directory, audits, store, authorization, catalog,
                new IdentityTokenService(Credentials.token(), "mongo-audit-fixture", 1800), mapper, keys, null, passwords, true);
        var mvc = MockMvcBuilders.standaloneSetup(new IdentityController(transactional(protocol)))
                .setControllerAdvice(new ApiErrors()).build();
        var login = post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(java.util.Map.of(
                "username", "operator", "password", coursePassword, "systems", List.of("course-project-management"))));
        String response = mvc.perform(login).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String bearer = "Bearer " + mapper.readTree(response).get("accessToken").asText();
        var event = new java.util.LinkedHashMap<>(java.util.Map.of("requestId", UUID.randomUUID().toString(),
                "type", "roster_changed", "objectType", "class", "objectId", "cpm-class-1", "target", "Fixture roster"));
        String body = mapper.writeValueAsString(event);
        mvc.perform(post("/auth/audit-logs").header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        var write = post("/auth/audit-logs").header("Authorization", bearer).header("X-API-Key", applicationKey)
                .contentType(MediaType.APPLICATION_JSON).content(body);
        mvc.perform(write).andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(1));
        mvc.perform(write).andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(1));
        event.put("target", "Modified event");
        mvc.perform(post("/auth/audit-logs").header("Authorization", bearer).header("X-API-Key", applicationKey)
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(event)))
                .andExpect(status().isConflict());
        assertThat(mongo.count(new org.springframework.data.mongodb.core.query.Query(), "auditEvents")).isEqualTo(1L);
        var read = get("/auth/audit-logs").header("Authorization", bearer);
        mvc.perform(read).andExpect(status().isForbidden());
        transaction.executeWithoutResult(status -> {
            store.lockConfiguration();
            store.saveAuditDepartments(1L, 1L, Set.of(1L));
        });
        mvc.perform(read).andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].actor.id").value(1)).andExpect(jsonPath("$.items[0].target").value("Fixture roster"));
    }

    @Test
    void bulkIdentityPasswordResetUsesExternalIdsAndRevokesExistingSessions() {
        var passwords = new BCryptPasswordEncoder(4);
        var oldCredential = new com.melonhub.rbac.dao.IdentitySessionStore.CredentialRow(
                1L, "operator", passwords.encode("Old-Identity-Password"));
        String tokenHash = Credentials.hash("identity-session-for-bulk-reset");
        transaction.executeWithoutResult(status -> {
            sessions.upsertCredential(1L, "operator", oldCredential.passwordHash());
            sessions.createSession(tokenHash, oldCredential, "course-project-management", Instant.now().plusSeconds(600));
        });
        mongo.insert(new Document("_id", 3L).append("externalId", "SG00003").append("name", "测试员工").append("enabled", true), "users");
        var management = new MongoManagementStore(mongo, sessions, store, audits, mock(WebhookUseCase.class), mock(Validator.class));
        String newPasswordHash = passwords.encode("New-Shared-Identity-Password");

        transaction.executeWithoutResult(status -> assertThat(management.setIdentityPasswords(
                List.of(1L, 3L), newPasswordHash, "operator")).isEqualTo(2));

        assertThat(passwords.matches("New-Shared-Identity-Password",
                sessions.credential("operator").orElseThrow().passwordHash())).isTrue();
        assertThat(passwords.matches("New-Shared-Identity-Password",
                sessions.credential("SG00003").orElseThrow().passwordHash())).isTrue();
        assertThat(sessions.activeSession(tokenHash, Instant.now())).isFalse();
        assertThat(mongo.count(org.springframework.data.mongodb.core.query.Query.query(
                org.springframework.data.mongodb.core.query.Criteria.where("action").is("USER_IDENTITY_PASSWORDS_BULK_SET")), "auditEvents"))
                .isEqualTo(1L);
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> management.setIdentityPasswords(
                List.of(1L, 1L), passwords.encode("Another-Identity-Password"), "operator")))
                .isInstanceOf(ApiException.class);
        assertThat(mongo.count(org.springframework.data.mongodb.core.query.Query.query(
                org.springframework.data.mongodb.core.query.Criteria.where("action").is("USER_IDENTITY_PASSWORDS_BULK_SET")), "auditEvents"))
                .isEqualTo(1L);
    }

    private <T> T transactional(T service) {
        var proxy = new ProxyFactory(service);
        proxy.setProxyTargetClass(true);
        var interceptor = new TransactionInterceptor();
        interceptor.setTransactionManager(transactions);
        interceptor.setTransactionAttributeSource(new AnnotationTransactionAttributeSource());
        proxy.addAdvice(interceptor);
        @SuppressWarnings("unchecked") T result = (T) proxy.getProxy();
        return result;
    }

    private ApplicationPermission addPermission(Long parent, String code, ApplicationPermission.Kind kind) {
        var permission = new ApplicationPermission(1L);
        permission.configure(parent, code, code, kind, null, 0, true);
        store.save(permission, true);
        return permission;
    }
}
