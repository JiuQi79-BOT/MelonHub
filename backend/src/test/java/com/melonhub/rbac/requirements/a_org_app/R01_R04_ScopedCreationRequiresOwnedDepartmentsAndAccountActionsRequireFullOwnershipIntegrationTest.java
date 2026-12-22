package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.Requests;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R01_R04_ScopedCreationRequiresOwnedDepartmentsAndAccountActionsRequireFullOwnershipIntegrationTest extends R02_UserLifecycleHttpFixture {
    @DisplayName("R2 未覆盖全部部门时仅可调整本部门成员关系")
    @Test void scopedCreationRequiresOwnedDepartmentsAndAccountActionsRequireFullOwnership() throws Exception {
        long other = secondDepartment();
        String scoped = scopedOperator();
        for (List<Long> rejected : List.of(List.<Long>of(), List.of(other), List.of(d1, other))) {
            exchange(post(USERS).header("Authorization", scoped),
                    new Requests.UserCreate(FULL_NAME, external + SECOND_PERSON, MAIL, rejected, null), FORBIDDEN);
        }
        String ownedExternal = external + SECOND_PERSON;
        long owned = exchange(post(USERS).header("Authorization", scoped),
                new Requests.UserCreate(FULL_NAME, ownedExternal, MAIL, List.of(d1), SHORTEST_PASSWORD), OK).path("id").asLong();
        assertThat(owned).isPositive();
        String ownedPath = USERS + "/" + owned;
        exchange(put(ownedPath + CREDENTIAL).header("Authorization", scoped), new Requests.IdentityPassword(UTF8_LIMIT), OK);
        exchange(delete(ownedPath + SESSIONS).header("Authorization", scoped), null, OK);
        exchange(patch(ownedPath + STATUS).header("Authorization", scoped), DISABLED, OK);
        assertThat(profile(ownedExternal).path("enabled").asBoolean()).isFalse();
        exchange(patch(ownedPath + STATUS).header("Authorization", scoped), ENABLED, OK);

        String path = userPath();
        call(put(path), new Requests.User(FULL_NAME, external, MAIL, List.of(d1, other)), OK);
        var valid = new Requests.User(FULL_NAME, external, MAIL, List.of(d1, other));
        for (Requests.User forbidden : List.of(
                new Requests.User(FULL_NAME, external, MAIL, List.of(d1)),
                new Requests.User(PROFILE_UPDATE, external, MAIL, valid.departmentIds()),
                new Requests.User(FULL_NAME, external + RENAMED, MAIL, valid.departmentIds()),
                new Requests.User(FULL_NAME, external, "", valid.departmentIds()))) {
            exchange(put(path).header("Authorization", scoped), forbidden, FORBIDDEN);
        }
        exchange(patch(path + STATUS).header("Authorization", scoped), DISABLED, FORBIDDEN);
        exchange(put(path + CREDENTIAL).header("Authorization", scoped), new Requests.IdentityPassword(UTF8_LIMIT), FORBIDDEN);
        exchange(delete(path + SESSIONS).header("Authorization", scoped), null, FORBIDDEN);
        exchange(delete(path).header("Authorization", scoped), null, FORBIDDEN);
        exchange(get(USERS).param("departmentId", String.valueOf(other)).header("Authorization", scoped), null, FORBIDDEN);

        var localRemoval = new Requests.User(FULL_NAME, external, MAIL, List.of(other));
        exchange(put(path).header("Authorization", scoped), localRemoval, OK);
        assertThat(ids(profile(external).path("departmentIds"))).containsExactly(other);
        exchange(put(path).header("Authorization", scoped), valid, FORBIDDEN);
        exchange(delete(ownedPath).header("Authorization", scoped), null, OK);

        call(put(path), new Requests.User(FULL_NAME, external, MAIL, List.of()), OK);
        exchange(delete(path + SESSIONS).header("Authorization", scoped), null, FORBIDDEN);
    }
}
