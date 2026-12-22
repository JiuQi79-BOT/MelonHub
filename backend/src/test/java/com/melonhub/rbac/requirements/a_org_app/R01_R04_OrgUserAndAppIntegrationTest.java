package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.port.error.ApiException;
import com.melonhub.rbac.requirements.support.RbacIntegrationSupport;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 对应需求：R1、R2、R3、R4（见 doc/requirements.md）。 */
class R01_R04_OrgUserAndAppIntegrationTest extends RbacIntegrationSupport {

    @DisplayName("R2 用户列表支持分页、关键词及筛选检索")
    @Test void usersArePagedAndSearchable() {
        Map<String, Object> page = r.users(external, null, null, null, 1, 1);
        assertThat(page.get("total")).isEqualTo(2L);
        assertThat((List<?>) page.get("items")).hasSize(1);
        assertThat(((Map<?, ?>) ((List<?>) page.get("items")).get(0)).get("departmentIds")).isEqualTo(List.of(d1, d2));
        assertThat(r.users(external, d2, null, null, 1, 20).get("total")).isEqualTo(1L);
        assertThat(r.users("%", null, null, null, 1, 20).get("total")).isEqualTo(0L);
    }

    @DisplayName("R4 控制台凭证与业务 API Key 严格隔离不可混用")
    @Test void adminAndBusinessEndpointsRequireDistinctCredentials() throws Exception {
        mvc.perform(get("/api/admin/users")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/users").header("X-API-Key", key1)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/departments").header("Authorization", "Bearer fake")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/departments").header("X-API-Key", key1)).andExpect(status().isOk());
    }

    @DisplayName("R4 紧急轮换密钥后旧密钥立即失效")
    @Test void keyRotationRejectsOldKeyImmediately() throws Exception {
        String fresh = r.rotateKey(a1, "test");
        mvc.perform(get("/api/v1/departments").header("X-API-Key", key1)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/departments").header("X-API-Key", fresh)).andExpect(status().isOk());
    }

    @DisplayName("R4 单软件支持多密钥独立有效期与吊销")
    @Test void applicationsCanHoldSeveralKeysWithExpiryAndRevocation() throws Exception {
        Map<String, Object> second = r.createKey(a1, new Requests.ApiKey("second", 30), "test");
        String key = (String) second.get("apiKey");
        mvc.perform(get("/api/v1/departments").header("X-API-Key", key)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/departments").header("X-API-Key", key1)).andExpect(status().isOk());
        long first = ((Number) r.keys(a1).stream().filter(k -> "默认密钥".equals(k.get("name"))).findFirst().orElseThrow().get("id")).longValue();
        r.revokeKey(a1, first, "test");
        assertThatThrownBy(() -> r.revokeKey(a1, first, "test")).isInstanceOf(ApiException.class);
        mvc.perform(get("/api/v1/departments").header("X-API-Key", key1)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/departments").header("X-API-Key", key)).andExpect(status().isOk());
        assertThat(r.keys(a1)).extracting(k -> k.get("status")).containsExactly("ACTIVE", "REVOKED");
        db.update("UPDATE application_keys SET expires_at=DATE_SUB(CURRENT_TIMESTAMP,INTERVAL 1 SECOND) WHERE id=?", second.get("id"));
        mvc.perform(get("/api/v1/departments").header("X-API-Key", key)).andExpect(status().isUnauthorized());
    }


    @Test void scopedMembershipChangesCannotEditAnOutsideDepartmentOrSharedProfile() {
        List<Long> scope = List.of(d1);
        assertThatThrownBy(() -> r.user(new Requests.User("User", external, "", List.of(d1)), u1, "test", scope))
                .isInstanceOf(ApiException.class).hasMessageContaining("范围");
        assertThatThrownBy(() -> r.user(new Requests.User("User", external, "changed@example.com", List.of(d1, d2)), u1, "test", scope))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> r.user(new Requests.User("Other", external, "", List.of(d1, d2)), u1, "test", scope))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> r.user(new Requests.User("User", "modified", "", List.of(d1, d2)), u1, "test", scope))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> r.deleteUser(u1, "test", scope)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> r.user(new Requests.User("User", external, "", List.of(d1)), u2, "test", List.of(d2)))
                .isInstanceOf(ApiException.class);
        assertThat(r.user(new Requests.User("User", external, "", List.of(d2)), u1, "test", scope)).isEqualTo(u1);
        assertThat(r.users(external, d1, true, scope, 1, 10).get("total")).isEqualTo(1L);
        assertThat(r.users(external, d2, true, List.of(d2), 1, 10).get("total")).isEqualTo(1L);
    }

    @Test void scopedCreationRequiresOwnedDepartmentsAndAccountActionsRequireFullOwnership() {
        List<Long> scope = List.of(d1);
        for (List<Long> departments : List.of(List.<Long>of(), List.of(d2), List.of(d1, d2))) {
            assertThatThrownBy(() -> r.user(new Requests.User("New", external + "-new", "", departments), null, "test", scope))
                    .isInstanceOf(ApiException.class);
        }
        long id = r.user(new Requests.User("New", external + "-new", "", List.of(d1)), null, "test", scope);
        assertThat(r.revokeUserSessions(id, "test", scope)).isZero();
        r.userStatus(id, false, "test", scope);
        assertThat(r.users(external + "-new", null, false, scope, 1, 10).get("total")).isEqualTo(1L);
        r.userStatus(id, true, "test", scope);
        r.user(new Requests.User("Renamed", external + "-new", "", List.of()), id, "test", scope);
        assertThatThrownBy(() -> r.lockOwnedUser(id, scope)).isInstanceOf(ApiException.class);
        r.deleteUser(id, "test", null);
        assertThat(r.users(external + "-new", null, null, null, 1, 10).get("total")).isEqualTo(0L);
    }

    @Test void applicationLifecycleKeepsItsOwnKeysAndIndependentLimits() throws Exception {
        r.updateApplication(a2, new Requests.Application("New App", "updated-" + a2, "changed", "Owner"), "test");
        for (Integer limit : java.util.Arrays.asList(1, 0, null)) {
            r.applicationRateLimit(a2, limit, "test");
            assertThat(r.applications(List.of(a2))).singleElement().satisfies(row -> {
                assertThat(row).containsEntry("name", "New App").containsEntry("code", "updated-" + a2);
                assertThat(row.get("rateLimit")).isEqualTo(limit);
            });
        }
        r.applicationStatus(a2, false, "test");
        mvc.perform(get("/api/v1/departments").header("X-API-Key", key2)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/departments").header("X-API-Key", key1)).andExpect(status().isOk());
        r.applicationStatus(a2, true, "test");
        mvc.perform(get("/api/v1/departments").header("X-API-Key", key2)).andExpect(status().isOk());
        r.deleteApplication(a2, "test");
        assertThat(r.applications(List.of(a2))).isEmpty();
    }

    @Test void directoryEditsAndRenamesHaveNoRoleOrApplicationDimension() {
        long id = r.department(new Requests.Department("Temporary", "new-" + u1), null, "test");
        r.department(new Requests.Department("Updated", "edited-" + u1), id, "test");
        assertThat(r.departments(List.of(id))).singleElement().satisfies(row ->
                assertThat(row).containsEntry("name", "Updated").doesNotContainKeys("roleCount", "applicationId"));
        r.user(new Requests.User("Renamed", external + "-updated", "new@example.com", List.of(id)), u1, "test");
        assertThat(r.departmentUsers(id)).singleElement().satisfies(row ->
                assertThat(row).containsEntry("externalId", external + "-updated").doesNotContainKeys("roleIds", "activeDepartmentId"));
        assertThatThrownBy(() -> r.deleteDepartment(id, "test")).isInstanceOf(ApiException.class);
        r.deleteUser(u1, "test", List.of(id));
        r.deleteDepartment(id, "test");
        assertThat(r.departments(List.of(id))).isEmpty();
    }

    @Test void missingTargetsRejectMutationsBeforeSideEffects() {
        long absent = Long.MAX_VALUE;
        var missingUser = new Requests.User("Missing", external + "-absent", "", List.of(absent));
        assertThatThrownBy(() -> r.user(missingUser, null, "test")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> r.department(new Requests.Department("Missing", "missing"), absent, "test")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> r.deleteDepartment(absent, "test")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> r.deleteUser(absent, "test", null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> r.applicationRateLimit(absent, 100, "test")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> r.updateApplication(absent, new Requests.Application("Missing", "missing", ""), "test")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> r.applicationStatus(absent, false, "test")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> r.deleteApplication(absent, "test")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> r.createKey(absent, new Requests.ApiKey("x", 1), "test")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> r.keys(absent)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> r.revokeKey(absent, 1, "test")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> r.rotateKey(absent, "test")).isInstanceOf(ApiException.class);
    }

    @org.springframework.beans.factory.annotation.Autowired
    com.melonhub.rbac.service.port.governance.OrganizationImportUseCase organization;

    @Test void hierarchyReimportDoesNotCreateOrInheritGrants() {
        var root = new Requests.DepartmentImportRow("根部门", "root-" + u1, "组长", null);
        var child = new Requests.DepartmentImportRow("子部门", "child-" + u1, null, root.code());
        var rows = new Requests.DepartmentImport(List.of(root, child));
        var before = db.queryForObject("SELECT COUNT(*) FROM global_role_grants", Long.class);
        assertThat(organization.importHierarchy(rows, "test")).containsEntry("created", 2);
        assertThat(organization.importHierarchy(rows, "test")).containsEntry("created", 0);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM global_role_grants", Long.class)).isEqualTo(before);
        assertThatThrownBy(() -> organization.importHierarchy(new Requests.DepartmentImport(List.of(
                new Requests.DepartmentImportRow("修改后的名称", child.code(), null, root.code()))), "test"))
                .isInstanceOf(ApiException.class);
    }

    @Test void conflictingAndCyclicDepartmentsCannotBeImported() {
        var one = new Requests.DepartmentImportRow("一级", "a", "组长", null);
        var two = new Requests.DepartmentImportRow("二级", "b", null, "a");
        for (List<Requests.DepartmentImportRow> invalid : List.of(
                List.of(one, one),
                List.of(one, new Requests.DepartmentImportRow("一级", "b", null, null)),
                List.of(new Requests.DepartmentImportRow("一级", "a", null, "a")),
                List.of(two, new Requests.DepartmentImportRow("一级", "a", "组长", "b")),
                List.of(new Requests.DepartmentImportRow("一级", "absent-node", null, "missing-parent")),
                List.of(two, one))) {
            assertThatThrownBy(() -> organization.importHierarchy(new Requests.DepartmentImport(invalid), "test"))
                    .isInstanceOf(ApiException.class);
        }
    }
}
