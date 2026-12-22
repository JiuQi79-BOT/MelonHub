package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind;
import com.melonhub.rbac.dto.Requests;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R02_MembershipsKeepSessionsWhileIdentityAndAccountChangesRevokeThemHttpTest extends R02_UserLifecycleHttpFixture {
    @DisplayName("R2 多应用会话和既有授予跨调岗保留，改外部标识、停用及强制下线立即撤销会话")
    @Test void membershipsKeepSessionsWhileIdentityAndAccountChangesRevokeThem() throws Exception {
        long other = secondDepartment();
        user = create(USERS, new Requests.UserCreate(FULL_NAME, external + SECOND_PERSON, MAIL,
                List.of(d1), SHORTEST_PASSWORD), OK);
        String username = external + SECOND_PERSON;
        String path = userPath();
        long firstLogin = permission(a1, null, LOGIN, PermissionKind.LOGIN);
        long secondLogin = permission(a2, null, LOGIN, PermissionKind.LOGIN);
        long role = role(ROLE, NONE, Set.of(firstLogin, secondLogin));
        call(put(grant(role)), Map.of(), OK);

        String first = identityLogin(username, SHORTEST_PASSWORD);
        for (List<Long> departments : List.of(List.of(other), List.of(d1, other), List.<Long>of())) {
            call(put(path), new Requests.User(FULL_NAME, username, MAIL, departments), OK);
            assertThat(ids(profile(username).path("departmentIds"))).containsExactlyInAnyOrderElementsOf(departments);
            assertIdentity(first, OK);
            assertGrants(role);
        }

        call(put(path), new Requests.User(PROFILE_UPDATE, username, MAIL, List.of()), OK);
        assertIdentity(first, OK);
        String renamed = username + RENAMED;
        call(put(path), new Requests.User(PROFILE_UPDATE, renamed, MAIL, List.of()), OK);
        assertIdentity(first, UNAUTHORIZED);
        callIdentityLogin(username, SHORTEST_PASSWORD, UNAUTHORIZED);
        String second = identityLogin(renamed, SHORTEST_PASSWORD);

        call(put(path + CREDENTIAL), new Requests.IdentityPassword(OVER_UTF8_LIMIT), BAD);
        assertIdentity(second, OK);
        call(put(path + CREDENTIAL), new Requests.IdentityPassword(UTF8_LIMIT), OK);
        assertIdentity(second, UNAUTHORIZED);
        callIdentityLogin(renamed, SHORTEST_PASSWORD, UNAUTHORIZED);

        String third = identityLogin(renamed, UTF8_LIMIT);
        call(patch(path + STATUS), DISABLED, OK);
        assertIdentity(third, UNAUTHORIZED);
        callIdentityLogin(renamed, UTF8_LIMIT, UNAUTHORIZED);
        assertGrants(role);
        call(patch(path + STATUS), ENABLED, OK);

        String fourth = identityLogin(renamed, UTF8_LIMIT);
        String fifth = identityLogin(renamed, UTF8_LIMIT);
        assertThat(call(delete(path + SESSIONS), null, OK).required("revoked").intValue()).isEqualTo(2);
        assertIdentity(fourth, UNAUTHORIZED);
        assertIdentity(fifth, UNAUTHORIZED);
        assertThat(call(delete(path + SESSIONS), null, OK).required("revoked").intValue()).isZero();
        assertGrants(role);

        String last = identityLogin(renamed, UTF8_LIMIT);
        call(delete(path), null, OK);
        assertIdentity(last, UNAUTHORIZED);
        assertThat(call(get(USERS).param("keyword", renamed), null, OK).path("items")).isEmpty();
        call(delete(path), null, MISSING);
    }
}
