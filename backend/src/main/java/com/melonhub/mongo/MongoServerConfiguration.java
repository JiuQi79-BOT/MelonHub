package com.melonhub.mongo;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.melonhub.rbac.cache.PermissionCache;
import com.melonhub.rbac.config.IdentityConfiguration;
import com.melonhub.rbac.config.WebConfiguration;
import com.melonhub.rbac.controller.AuthorizationController;
import com.melonhub.rbac.controller.ConsoleIdentityController;
import com.melonhub.rbac.controller.IdentityController;
import com.melonhub.rbac.dao.MongoApplicationKeyAuthenticator;
import com.melonhub.rbac.dao.MongoAuthorizationStore;
import com.melonhub.rbac.dao.MongoCourseAuditStore;
import com.melonhub.rbac.dao.MongoIdentityDirectoryStore;
import com.melonhub.rbac.dao.MongoIdentitySessionStore;
import com.melonhub.rbac.dao.MongoManagementStore;
import com.melonhub.rbac.dao.MongoWebhookRepository;
import com.melonhub.rbac.dto.AuthorizationContracts.ConsoleScopeInput;
import com.melonhub.rbac.dto.AuthorizationContracts.ConsoleScopeKind;
import com.melonhub.rbac.dto.AuthorizationContracts.GrantInput;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionInput;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind;
import com.melonhub.rbac.dto.AuthorizationContracts.RoleInput;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.exception.ApiErrors;
import com.melonhub.rbac.exception.ApiException;
import com.melonhub.rbac.identity.IdentityTokenService;
import com.melonhub.rbac.security.AdminFunctionGuard;
import com.melonhub.rbac.security.AdminFunction;
import com.melonhub.rbac.security.ApiGuard;
import com.melonhub.rbac.security.GlobalRateLimiter;
import com.melonhub.rbac.service.ApiCatalogService;
import com.melonhub.rbac.service.AuthorizationService;
import com.melonhub.rbac.service.ConsoleIdentityService;
import com.melonhub.rbac.service.IdentityProtocolService;
import com.melonhub.rbac.service.port.ApiCatalogUseCase;
import com.melonhub.rbac.service.port.AuthorizationEventSink;
import com.melonhub.rbac.service.port.AuthorizationUseCase;
import com.melonhub.rbac.service.port.ConsoleIdentityUseCase;
import com.melonhub.rbac.service.port.WebhookUseCase;
import com.melonhub.rbac.service.ddd.application.DddWebhookService;
import com.melonhub.rbac.service.ddd.infrastructure.SpringPlatformGatewaysAdapter;
import com.mongodb.ConnectionString;
import com.mongodb.ReadConcern;
import com.mongodb.TransactionOptions;
import com.mongodb.WriteConcern;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.MongoTransactionManager;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.SimpleMongoClientDatabaseFactory;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;

/** 独立启动 MongoDB 版后端，配置和调用链不加载 JDBC、JPA 或 Flyway。 */
@Configuration(proxyBeanMethods = false)
@EnableAutoConfiguration(exclude = {DataSourceAutoConfiguration.class, HibernateJpaAutoConfiguration.class, FlywayAutoConfiguration.class})
@EnableTransactionManagement(proxyTargetClass = true)
@EnableScheduling
@Import({IdentityConfiguration.class, WebConfiguration.class, AdminFunctionGuard.class, ApiErrors.class,
        PermissionCache.class, GlobalRateLimiter.class, AuthorizationController.class, ConsoleIdentityController.class,
        IdentityController.class, MongoManagementController.class})
public class MongoServerConfiguration {
    @Bean(destroyMethod = "close")
    MongoClient mongoClient(@Value("${MELONHUB_MONGODB_URI}") String uri) {
        var connection = new ConnectionString(uri);
        if (connection.getCredential() == null || connection.getRequiredReplicaSetName() == null
                || connection.getDatabase() == null || !connection.getDatabase().matches("melonhub_[a-z0-9_]{1,45}")) {
            throw new IllegalArgumentException("MongoDB requires an authenticated replica set and a dedicated melonhub_ database");
        }
        return MongoClients.create(connection);
    }

    @Bean
    SimpleMongoClientDatabaseFactory mongoDatabaseFactory(MongoClient client, @Value("${MELONHUB_MONGODB_URI}") String uri) {
        return new SimpleMongoClientDatabaseFactory(client, new ConnectionString(uri).getDatabase());
    }

    @Bean
    MongoTemplate mongoTemplate(SimpleMongoClientDatabaseFactory factory) { return new MongoTemplate(factory); }

    @Bean
    MongoTransactionManager transactionManager(SimpleMongoClientDatabaseFactory factory) {
        return new MongoTransactionManager(factory, TransactionOptions.builder().readConcern(ReadConcern.SNAPSHOT)
                .writeConcern(WriteConcern.MAJORITY).build());
    }

    @Bean(initMethod = "initialize")
    MongoAuthorizationStore authorizationStore(MongoTemplate mongo, @Value("${melonhub.admin-username}") String username) {
        return new MongoAuthorizationStore(mongo, username);
    }

    @Bean(initMethod = "initialize")
    MongoIdentitySessionStore sessionStore(MongoTemplate mongo) { return new MongoIdentitySessionStore(mongo); }

    @Bean(initMethod = "initialize")
    MongoIdentityDirectoryStore directoryStore(MongoTemplate mongo) { return new MongoIdentityDirectoryStore(mongo); }

    @Bean(initMethod = "initialize")
    MongoApplicationKeyAuthenticator applicationKeys(MongoTemplate mongo, MongoAuthorizationStore authorization) {
        return new MongoApplicationKeyAuthenticator(mongo, authorization);
    }

    @Bean(initMethod = "initialize")
    MongoCourseAuditStore auditStore(MongoTemplate mongo, MongoAuthorizationStore authorization, MongoIdentitySessionStore identity) {
        return new MongoCourseAuditStore(mongo, authorization, identity);
    }

    @Bean(initMethod = "initialize")
    MongoManagementStore managementStore(MongoTemplate mongo, MongoIdentitySessionStore identity,
                                        MongoAuthorizationStore authorization, MongoCourseAuditStore audit, WebhookUseCase webhooks,
                                        jakarta.validation.Validator validator) {
        return new MongoManagementStore(mongo, identity, authorization, audit, webhooks, validator);
    }

    @Bean(initMethod = "initialize")
    MongoWebhookRepository webhookRepository(MongoTemplate mongo) { return new MongoWebhookRepository(mongo); }

    @Bean
    WebhookUseCase webhooks(MongoWebhookRepository repository, MongoCourseAuditStore audit, ObjectMapper json,
                            PermissionCache cache, MongoTransactionManager transactions, PasswordEncoder passwords, IdentityTokenService tokens,
                            @Value("${melonhub.webhooks.delivery:true}") boolean enabled,
                            @Value("${melonhub.webhooks.timeout-millis:5000}") int timeoutMillis,
                            @Value("${melonhub.webhooks.max-attempts:8}") int maxAttempts,
                            @Value("${melonhub.webhooks.concurrency:4}") int concurrency) {
        var gateways = new SpringPlatformGatewaysAdapter(cache, transactions, passwords, tokens, json);
        return new DddWebhookService(repository, audit, gateways, gateways, gateways, enabled, timeoutMillis, maxAttempts, concurrency);
    }

    @Bean
    AuthorizationUseCase authorization(MongoAuthorizationStore store, MongoIdentityDirectoryStore directory,
                                       MongoIdentitySessionStore identity, MongoManagementStore subjects,
                                       MongoCourseAuditStore audit, PermissionCache cache, AuthorizationEventSink events,
                                       ObjectMapper mapper, MongoTransactionManager transactions) {
        return new AuthorizationService(store, directory, identity, subjects, audit, cache, events, mapper, transactions);
    }

    @Bean
    ApiCatalogUseCase apiCatalog(MongoAuthorizationStore store, MongoManagementStore subjects, AuthorizationUseCase authorization,
                                 MongoCourseAuditStore audit, PermissionCache cache, AuthorizationEventSink events) {
        return new ApiCatalogService(store, subjects, authorization, audit, cache, events);
    }

    @Bean
    ConsoleIdentityUseCase consoleIdentity(MongoIdentitySessionStore identity, MongoAuthorizationStore store,
                                           AuthorizationUseCase authorization, IdentityTokenService tokens,
                                           PasswordEncoder passwords, MongoCourseAuditStore audit) {
        return new ConsoleIdentityService(identity, store, authorization, tokens, passwords, audit);
    }

    @Bean
    IdentityProtocolService identityProtocol(MongoIdentitySessionStore identity, MongoIdentityDirectoryStore directory,
                                             MongoCourseAuditStore audit, MongoAuthorizationStore store,
                                             AuthorizationUseCase authorization, ApiCatalogUseCase catalog, IdentityTokenService tokens,
                                             ObjectMapper json, MongoApplicationKeyAuthenticator keys, PasswordEncoder passwords) {
        return new IdentityProtocolService(null, identity, directory, audit, store, authorization, catalog, tokens, json,
                keys, null, passwords, true);
    }

    @Bean
    ApiGuard apiGuard(MongoApplicationKeyAuthenticator keys, MongoManagementStore management, ConsoleIdentityUseCase console,
                      ObjectMapper json, GlobalRateLimiter rateLimiter,
                      @Value("${melonhub.rate-limit.login-per-minute:10}") int loginsPerMinute,
                      @Value("${melonhub.rate-limit.application-per-second:1000}") int defaultLimit) {
        return new ApiGuard(keys, ignored -> { throw ApiException.unauthorized(); }, console, json, rateLimiter,
                app -> management.applicationRateLimit(app, defaultLimit), loginsPerMinute, true);
    }

    @Bean
    ApplicationRunner mongoConsoleBootstrap(MongoAuthorizationStore store, MongoManagementStore management,
                                            MongoIdentitySessionStore identity, AuthorizationUseCase authorization,
                                            ConsoleIdentityUseCase console, MongoTransactionManager transactions,
                                            PasswordEncoder passwords, @Value("${melonhub.admin-username}") String username,
                                            @Value("${melonhub.admin-password}") String password,
                                            @Value("${MELONHUB_SCOPED_ADMIN_PASSWORDS:}") String scopedPasswordsJson,
                                            ObjectMapper mapper,
                                            @Value("${melonhub.identity.bootstrap-console-admin:false}") boolean enabled) {
        return arguments -> {
            if (!enabled) {
                if (store.applicationId(ConsoleIdentityUseCase.APPLICATION_CODE).isEmpty()) {
                    throw new IllegalStateException("MongoDB console has not been initialized");
                }
                return;
            }
            if (!username.matches(Requests.USERNAME) || password.isBlank() || password.length() < 12
                    || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
                throw new IllegalStateException("Invalid MongoDB bootstrap administrator credentials");
            }
            new TransactionTemplate(transactions).executeWithoutResult(status -> {
                long userId = identity.userByExternalId(username).map(user -> user.id())
                        .orElseGet(() -> management.saveUser(null, new Requests.User(username, username, "", List.of()), "system", null));
                if (identity.credential(username).isEmpty()) management.setPassword(userId, passwords.encode(password), "system", null);
                long app = store.applicationId(ConsoleIdentityUseCase.APPLICATION_CODE).orElseGet(() -> management.saveApplication(null,
                        new Requests.Application("MelonHub 控制台", ConsoleIdentityUseCase.APPLICATION_CODE, "统一权限管理"), "system"));
                var role = authorization.roles().stream().filter(entry -> entry.code().equals(MongoAuthorizationStore.SUPER_ADMIN_ROLE)).findFirst();
                long roleId;
                if (role.isEmpty()) {
                    long login = authorization.savePermission(app, null, new PermissionInput(null, "console.login", "控制台登录",
                            PermissionKind.LOGIN, null, 0, true), "system").id();
                    long page = authorization.savePermission(app, null, new PermissionInput(login, "console.authorization", "授权管理",
                            PermissionKind.PAGE, "/authorization", 1, true), "system").id();
                    Set<Long> permissions = new HashSet<>(Set.of(login, page));
                    for (AdminFunction function : AdminFunction.values()) {
                        permissions.add(authorization.savePermission(app, null, new PermissionInput(page, function.code(), function.code(),
                                PermissionKind.BUTTON, null, 2 + function.ordinal(), true), "system").id());
                    }
                    roleId = authorization.saveRole(null, new RoleInput(MongoAuthorizationStore.SUPER_ADMIN_ROLE, "平台超级管理员", "首次引导角色",
                            true, Set.of(), permissions), "system").id();
                } else {
                    var seed = role.orElseThrow();
                    Set<Long> consolePermissions = new HashSet<>(authorization.permissions(app).stream().map(permission -> permission.id()).toList());
                    if (!seed.enabled() || !seed.parentIds().isEmpty() || !consolePermissions.containsAll(seed.permissionIds())) {
                        throw new IllegalStateException("The MongoDB super administrator seed is not limited to the console");
                    }
                    roleId = seed.id();
                }
                if (store.grant(userId, roleId).filter(grant -> grant.expiresAt() == null).isEmpty()) {
                    authorization.grant(userId, roleId, new GrantInput(null), "system");
                }
                authorization.saveConsoleScope(userId, new ConsoleScopeInput(ConsoleScopeKind.PLATFORM, null), "system");
                String bearer = "Bearer " + console.login(username, password, null).accessToken();
                var operator = console.operator(bearer);
                if (!operator.allDepartments() || !operator.allApplications() || !operator.functions().containsAll(List.of(AdminFunction.values()))) {
                    throw new IllegalStateException("MongoDB bootstrap did not grant the required platform capabilities");
                }
                console.logout(bearer);
            });
            Map<String, String> scopedPasswords;
            try {
                scopedPasswords = scopedPasswordsJson.isBlank() ? Map.of()
                        : mapper.readValue(scopedPasswordsJson, new TypeReference<Map<String, String>>() {});
            } catch (java.io.IOException error) {
                throw new IllegalStateException("Invalid scoped administrator credential map");
            }
            var departments = management.departments(null);
            var applications = management.applications(null);
            var passwordHashes = new HashMap<String, String>();
            for (var group : List.of(departments, applications)) {
                for (var entry : group) {
                    String account = entry.get("name") + ".admin";
                    if (identity.credential(account).isPresent()) continue;
                    String raw = scopedPasswords.get(account);
                    if (raw == null || raw.length() < 12 || raw.isBlank()
                            || raw.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
                        throw new IllegalStateException("Missing or invalid scoped administrator credential");
                    }
                    passwordHashes.put(account, passwords.encode(raw));
                }
            }
            new TransactionTemplate(transactions).executeWithoutResult(status -> {
                long app = store.applicationId(ConsoleIdentityUseCase.APPLICATION_CODE).orElseThrow();
                var departmentFunctions = Set.of(AdminFunction.ORG_VIEW, AdminFunction.USER_STATUS, AdminFunction.DOMAIN_VIEW,
                        AdminFunction.DOMAIN_CONFIGURE, AdminFunction.DOMAIN_ASSIGN, AdminFunction.DOMAIN_TRANSFER,
                        AdminFunction.GOVERNANCE_VIEW, AdminFunction.REQUEST_APPROVE, AdminFunction.REVIEW_MANAGE,
                        AdminFunction.AUDIT_VIEW, AdminFunction.SYSTEM_VIEW);
                var applicationFunctions = new HashSet<>(departmentFunctions);
                applicationFunctions.remove(AdminFunction.USER_STATUS);
                applicationFunctions.add(AdminFunction.APPLICATION_CREDENTIALS);
                long departmentRole = scopedRole(authorization, app, "platform.department-admin", "部门管理员", departmentFunctions);
                long applicationRole = scopedRole(authorization, app, "platform.application-admin", "软件管理员", applicationFunctions);
                for (var department : departments) {
                    long id = (long) department.get("id");
                    initializeScopedAdmin(identity, management, authorization, department.get("name") + ".admin",
                            List.of(id), new ConsoleScopeInput(ConsoleScopeKind.DEPARTMENT, id), departmentRole,
                            passwordHashes.get(department.get("name") + ".admin"));
                }
                for (var application : applications) {
                    long id = (long) application.get("id");
                    initializeScopedAdmin(identity, management, authorization, application.get("name") + ".admin",
                            List.of(), new ConsoleScopeInput(ConsoleScopeKind.APPLICATION, id), applicationRole,
                            passwordHashes.get(application.get("name") + ".admin"));
                }
            });
        };
    }

    private static long scopedRole(AuthorizationUseCase authorization, long app, String code, String name, Set<AdminFunction> functions) {
        var current = authorization.roles().stream().filter(role -> role.code().equals(code)).findFirst();
        if (current.isPresent()) return current.orElseThrow().id();
        Set<String> codes = functions.stream().map(AdminFunction::code).collect(Collectors.toSet());
        Set<Long> permissions = authorization.permissions(app).stream().filter(permission -> codes.contains(permission.code()))
                .map(permission -> permission.id()).collect(Collectors.toSet());
        var login = authorization.permissions(app).stream().filter(permission -> permission.code().equals("console.login"))
                .findFirst().orElseThrow(() -> new IllegalStateException("Missing console login permission"));
        permissions.add(login.id());
        if (permissions.size() != functions.size() + 1) throw new IllegalStateException("Missing console permission in scoped role");
        return authorization.saveRole(null, new RoleInput(code, name, "", true, Set.of(), permissions), "system").id();
    }

    private static void initializeScopedAdmin(MongoIdentitySessionStore identity, MongoManagementStore management,
                                              AuthorizationUseCase authorization, String username, List<Long> departments,
                                              ConsoleScopeInput scope, long role, String passwordHash) {
        if (username.length() > 100) throw new IllegalStateException("Administrator name exceeds the user identifier limit");
        var existing = identity.userByExternalId(username);
        if (existing.isPresent()) {
            long userId = existing.orElseThrow().id();
            if (!scope.equals(authorization.consoleScope(userId))) {
                throw new IllegalStateException("A scoped administrator username is already in use");
            }
            if (passwordHash != null && identity.credential(username).isEmpty()) management.setPassword(userId, passwordHash, "system", null);
            return;
        }
        if (passwordHash == null) throw new IllegalStateException("Scoped administrator changed during initialization");
        long user = management.saveUser(null, new Requests.User(username, username, "", departments), "system", null);
        authorization.grant(user, role, new GrantInput(null), "system");
        authorization.saveConsoleScope(user, scope, "system");
        management.setPassword(user, passwordHash, "system", null);
    }
}
