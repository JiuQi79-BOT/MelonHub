package com.melonhub.rbac.requirements.b_rbac_domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.dto.ApiCatalogContracts.*;
import com.melonhub.rbac.dto.AuthorizationContracts.*;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.requirements.support.RequirementHttpSupport;
import com.melonhub.rbac.service.port.identity.IdentityUseCase;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** R7–R14。日期以运行时刻为基准，服务端分配的 ID 在交易中取得。 */
class GrantAndGovernanceHttpTest extends RequirementHttpSupport {
    private static final String SYSTEM = "s1-", OTHER_SYSTEM = "s2-", ABSENT = "missing";
    private static final String PURPOSE = "职责变更", TOKEN = "Authorization", APPLICATION = "X-MelonHub-Application";
    private static final String SIGN_IN = "/auth/login", SELF = "/auth/me", SIGN_OUT = "/auth/logout";
    private static final String API = "read", ROUTE = "/items/{id}", CHANGED = "/items/{number}", OTHER = "other";
    private static final String KEY_NAME = "审批演练", DECISION = "/decision", REVIEWS = GOVERNANCE + "/reviews";
    private static final String SHORT_PASSWORD = "a".repeat(7), EIGHT_BYTES = "a".repeat(8);
    private static final String EXACT_BYTES = "字".repeat(24), OVER_BYTES = EXACT_BYTES + "x";
    private static final List<String> BAD_ROUTES = List.of("items", "/a//b", "/{id}/{id}", "/{1id}", "/a?q=b", "/a b");
    private static final List<Integer> BAD_DURATIONS = List.of(-1, 0, 3651);
    private static final List<Integer> INVALID_PAGES = List.of(-1, 0);
    private static final List<Integer> VALID_SIZES = List.of(1, 199, 200);
    private static final List<Integer> INVALID_SIZES = List.of(-1, 0, 201);
    private static final int MIN_DAYS = 1, MAX_DAYS = 3650, VERSION = 1;
    private static final Set<Long> EMPTY_APPS = Set.of();
    private static final OperationInput READ = new OperationInput(API, PURPOSE, Method.GET, ROUTE, true);
    private static final OperationInput OVERLAP = new OperationInput(OTHER, PURPOSE, Method.GET, CHANGED, true);
    private static final OperationInput DISABLED = new OperationInput(API, PURPOSE, Method.GET, ROUTE, false);
    private static final String MUTEX = "MUTUAL_EXCLUSION", USER_ROLE = "USER_ROLE";
    private static final List<String> READ_PATHS = List.of(SELF, "/auth/permissions/" + PAGE,
            "/auth/api-permissions", "/auth/api-permissions/" + API);
    private static final List<List<OperationInput>> BAD_CATALOGS = List.of(List.of(READ, READ), List.of(READ, OVERLAP));
    private static final String MAX_OPERATION = "x".repeat(100), TOO_LONG_OPERATION = MAX_OPERATION + "x";
    private static final String REJECT = "REJECT", APPROVE = "APPROVE", REVOKE = "REVOKE", KEEP = "KEEP";
    private static final String KEPT = "KEPT", APPROVED = "APPROVED", REJECTED = "REJECTED";
    private static final Instant PAST = Instant.EPOCH;
    private final Instant later = Instant.now().truncatedTo(ChronoUnit.SECONDS).plus(1, ChronoUnit.DAYS);
    @Autowired private IdentityUseCase identity;

    @Test void singleAndSetGrantsPreserveExpiryAndRejectInvalidReplacements() throws Exception {
        long first = role(ROLE, NONE, NONE);
        long second = role(SECOND, NONE, NONE);
        String path = grant(first);
        call(put(path), new GrantInput(PAST), BAD);
        call(put(path), new GrantInput(Instant.now()), BAD);
        call(put(grant(UNKNOWN)), Map.of(), MISSING);
        call(put(AUTH + "/users/" + UNKNOWN + "/roles/" + first), Map.of(), MISSING);
        assertGrants();
        var original = call(put(path), new GrantInput(later), OK);
        assertThat(original.required("expiresAt").asText()).isEqualTo(later.toString());
        call(put(grants()), Map.of("roleIds", List.of(first, second, first)), OK);
        assertGrants(first, second);
        assertThat(view(grants()).findValuesAsText("grantId")).contains(original.required("grantId").asText());
        assertThat(view(grants()).findValuesAsText("expiresAt")).contains(later.toString());
        call(put(grants()), Map.of("roleIds", List.of(first, UNKNOWN)), MISSING);
        assertGrants(first, second);
        call(put(rolePath(second)), roleBody(SECOND, NONE, NONE, false), OK);
        call(put(grants()), Map.of("roleIds", List.of(second)), CONFLICT);
        assertGrants(first, second);
        call(put(path), Map.of(), OK);
        assertThat(view(grants()).findValuesAsText("expiresAt")).doesNotContain(later.toString());
        call(delete(path), null, EMPTY);
        call(delete(path), null, MISSING);
        assertGrants(second);
        call(put(grants()), Map.of("roleIds", List.of()), OK);
        assertGrants();
    }

    @Test void batchRejectsDuplicatesMissingDisabledAndExpiredRowsWithoutPartialGrants() throws Exception {
        long reader = role(ROLE, NONE, NONE);
        long writer = role(SECOND, NONE, NONE);
        GrantImportRow one = new GrantImportRow(external, ROLE, null);
        GrantImportRow two = new GrantImportRow(external, SECOND, null);
        importRows(BAD, one, one);
        importRows(BAD, one, new GrantImportRow(external, SECOND, PAST));
        importRows(CONFLICT, one, new GrantImportRow(ABSENT, SECOND, null));
        importRows(CONFLICT, one, new GrantImportRow(external, ABSENT, null));
        call(put(rolePath(writer)), roleBody(SECOND, NONE, NONE, false), OK);
        importRows(CONFLICT, one, two);
        assertGrants();
        call(put(rolePath(writer)), roleBody(SECOND, NONE, NONE, true), OK);
        long constraint = create(RULES, Map.of("scope", USER_ROLE, "type", MUTEX, "enabled", true,
                "params", Map.of("leftRoleId", reader, "rightRoleId", writer)), CREATED);
        importRows(CONFLICT, one, two);
        assertGrants();
        call(delete(RULES + "/" + constraint), null, OK);
        assertThat(importRows(OK, one, two).required("created").intValue()).isEqualTo(2);
        assertThat(importRows(OK, one, two).required("unchanged").intValue()).isEqualTo(2);
        assertThat(importRows(OK, new GrantImportRow(external, ROLE, later)).required("updated").intValue()).isOne();
        assertGrants(reader, writer);
        assertThat(view(grants()).findValuesAsText("expiresAt")).contains(later.toString());
    }

    @Test void operationCreateEditDisableMapUnmapAndRetireChangeDiagnosis() throws Exception {
        long root = permission(a1, null, LOGIN, PermissionKind.LOGIN);
        long page = permission(a1, root, PAGE, PermissionKind.PAGE);
        long other = permission(a2, null, LOGIN, PermissionKind.LOGIN);
        long role = role(ROLE, NONE, Set.of(page));
        call(put(grant(role)), Map.of(), OK);
        String api = catalog(a1);
        String diagnosis = effective(a1).replace("/permissions", "/api-decision");
        assertDecision(diagnosis, false);
        long id = create(api, READ, CREATED);
        String item = api + "/" + id, mapping = item + "/permissions";
        call(put(item), OVERLAP, CONFLICT);
        call(put(mapping), new PermissionMapping(Set.of(other)), BAD);
        call(put(mapping), new PermissionMapping(Set.of(UNKNOWN)), BAD);
        assertDecision(diagnosis, false);
        call(put(mapping), new PermissionMapping(Set.of(page)), OK);
        assertDecision(diagnosis, true);
        call(put(item), DISABLED, OK);
        assertDecision(diagnosis, false);
        call(put(item), READ, OK);
        assertDecision(diagnosis, true);
        call(delete(item), null, CONFLICT);
        call(put(mapping), new PermissionMapping(NONE), OK);
        assertDecision(diagnosis, false);
        call(delete(item), null, EMPTY);
        call(delete(item), null, MISSING);
        call(put(item), READ, MISSING);
        for (String bad : BAD_ROUTES) {
            call(post(api), new OperationInput(OTHER, PURPOSE, Method.GET, bad, true), BAD);
        }
        call(get(diagnosis), null, BAD);
        call(get(diagnosis).param("operation", " "), null, BAD);
        call(get(diagnosis).param("operation", TOO_LONG_OPERATION), null, BAD);
        call(get(diagnosis).param("operation", MAX_OPERATION), null, OK);
    }

    @Test void catalogConflictPreviewAndImportAreNonMutating() throws Exception {
        String api = catalog(a1);
        for (List<OperationInput> rows : BAD_CATALOGS) {
            var input = new ImportInput(VERSION, rows);
            var result = call(post(api + "/preview"), input, OK);
            assertThat(result.findValuesAsText("change")).contains("CONFLICT");
            assertThat(view(api).size()).isZero();
            call(post(api + "/import"), input, CONFLICT);
            assertThat(view(api).size()).isZero();
        }
    }

    @Test void loginRequiresAuthorizedAudienceAndEveryReadStopsAfterLogout() throws Exception {
        long root = permission(a1, null, LOGIN, PermissionKind.LOGIN);
        long page = permission(a1, root, PAGE, PermissionKind.PAGE);
        String name = PERSON + suffix;
        user = identity.provisionUser(new Requests.User(PERSON, name, "", List.of()), PASSWORD, ACTOR);
        String target = SYSTEM + suffix;
        List<String> single = List.of(target);
        signIn(name, PASSWORD, single, FORBIDDEN);
        long id = role(ROLE, NONE, Set.of(page));
        call(put(grant(id)), Map.of(), OK);
        signIn(name, PASSWORD, List.of(target, target), BAD);
        signIn(name, PASSWORD, List.of(target, OTHER_SYSTEM + suffix), FORBIDDEN);
        signIn(name, PASSWORD, List.of(ABSENT), FORBIDDEN);
        signIn(name, OVER_BYTES, single, UNAUTHORIZED);
        signIn(ABSENT, PASSWORD, single, UNAUTHORIZED);
        signIn(name, EIGHT_BYTES, single, UNAUTHORIZED);
        String token = signIn(name, PASSWORD, single, OK);
        for (String path : READ_PATHS) {
            exchange(get(path).header(TOKEN, token), null, OK);
            exchange(get(path).header(TOKEN, token).header(APPLICATION, OTHER_SYSTEM + suffix), null, UNAUTHORIZED);
        }
        exchange(post(SIGN_OUT).header(TOKEN, token), null, EMPTY);
        for (String path : READ_PATHS) exchange(get(path).header(TOKEN, token), null, UNAUTHORIZED);
    }

    @Test void passwordUsesByteLimitAndForcedLogoutRevokesSession() throws Exception {
        String passwordPath = USERS + "/" + user + "/identity-password";
        List<String> systems = List.of(SYSTEM + suffix);
        long root = permission(a1, null, LOGIN, PermissionKind.LOGIN);
        call(put(grant(role(ROLE, NONE, Set.of(root)))), Map.of(), OK);
        call(put(passwordPath), new Requests.IdentityPassword(SHORT_PASSWORD), BAD);
        call(put(passwordPath), new Requests.IdentityPassword(OVER_BYTES), BAD);
        call(put(passwordPath), new Requests.IdentityPassword(EIGHT_BYTES), OK);
        String token = signIn(external, EIGHT_BYTES, systems, OK);
        call(put(passwordPath), new Requests.IdentityPassword(EXACT_BYTES), OK);
        exchange(get(SELF).header(TOKEN, token), null, UNAUTHORIZED);
        signIn(external, EIGHT_BYTES, systems, UNAUTHORIZED);
        token = signIn(external, EXACT_BYTES, systems, OK);
        call(delete(USERS + "/" + user + "/sessions"), null, OK);
        exchange(get(SELF).header(TOKEN, token), null, UNAUTHORIZED);
    }

    @Test void rejectsOrApprovesRequestsAndKeepsReviewsOnlyOnMatchingScope() throws Exception {
        long root = permission(a1, null, LOGIN, PermissionKind.LOGIN);
        long id = role(ROLE, NONE, Set.of(root));
        String key = (String) r.createKey(a1, new Requests.ApiKey(KEY_NAME, null), ACTOR).get("apiKey");
        for (int days : BAD_DURATIONS) requestRole(key, id, days, BAD);
        requestRole(key, UNKNOWN, MIN_DAYS, MISSING);
        long rejected = requestRole(key, id, MIN_DAYS, CREATED);
        decide(rejected, KEEP, Set.of(a1), BAD);
        decide(rejected, REJECT, EMPTY_APPS, CONFLICT);
        assertThat(decide(rejected, REJECT, Set.of(a1), OK)).isEqualTo(REJECTED);
        decide(rejected, REJECT, Set.of(a1), CONFLICT);
        assertGrants();
        var review = new GlobalReviewInput(user, id, PURPOSE);
        call(post(REVIEWS), review, MISSING);
        long approved = requestRole(key, id, MAX_DAYS, CREATED);
        assertThat(decide(approved, APPROVE, Set.of(a1), OK)).isEqualTo(APPROVED);
        assertGrants(id);
        long open = create(REVIEWS, review, CREATED);
        decide(open, APPROVE, Set.of(a1), BAD);
        decide(open, KEEP, Set.of(a2), CONFLICT);
        assertThat(decide(open, KEEP, Set.of(a1), OK)).isEqualTo(KEPT);
        decide(open, REVOKE, Set.of(a1), CONFLICT);
        decide(UNKNOWN, REJECT, Set.of(a1), MISSING);
        assertGrants(id);
    }

    @Test void governancePaginationBoundariesAndUnknownStatus() throws Exception {
        for (int size : VALID_SIZES) call(get(GOVERNANCE).param("size", "" + size), null, OK);
        for (int size : INVALID_SIZES) call(get(GOVERNANCE).param("size", "" + size), null, BAD);
        for (int page : INVALID_PAGES) call(get(GOVERNANCE).param("page", "" + page), null, BAD);
        call(get(GOVERNANCE).param("status", ABSENT), null, BAD);
    }

    private JsonNode importRows(int expected, GrantImportRow... data) throws Exception {
        return call(post(IMPORT), new GrantImportInput(List.of(data)), expected);
    }
    private void assertDecision(String path, boolean allowed) throws Exception {
        assertThat(call(get(path).param("operation", API), null, OK).required("allowed").asBoolean()).isEqualTo(allowed);
    }
    private String signIn(String username, String password, List<String> systems, int status) throws Exception {
        var body = exchange(post(SIGN_IN), new Requests.IdentityLogin(username, password, systems), status);
        return status == OK ? "Bearer " + body.required("accessToken").asText() : "";
    }
    private long requestRole(String key, long id, int days, int status) throws Exception {
        return exchange(post(REQUEST).header("X-API-Key", key), new GlobalRequestInput(external, id, PURPOSE, days), status)
                .path("id").asLong();
    }
    private String decide(long id, String action, Set<Long> applications, int status) throws Exception {
        return call(post(GOVERNANCE + "/" + id + DECISION),
                new GlobalDecisionInput(GovernanceDecision.valueOf(action), null, applications), status).path("status").asText();
    }
}
