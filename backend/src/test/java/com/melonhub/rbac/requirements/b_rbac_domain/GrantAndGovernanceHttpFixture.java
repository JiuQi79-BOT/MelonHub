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
import org.springframework.beans.factory.annotation.Autowired;

/** R7–R14。日期以运行时刻为基准，服务端分配的 ID 在交易中取得。 */
abstract class GrantAndGovernanceHttpFixture extends RequirementHttpSupport {
    protected static final String SYSTEM = "s1-", OTHER_SYSTEM = "s2-", ABSENT = "missing";
    protected static final String PURPOSE = "职责变更", TOKEN = "Authorization", APPLICATION = "X-MelonHub-Application";
    protected static final String SIGN_IN = "/auth/login", SELF = "/auth/me", SIGN_OUT = "/auth/logout";
    protected static final String API = "read", ROUTE = "/items/{id}", CHANGED = "/items/{number}", OTHER = "other";
    protected static final String KEY_NAME = "审批演练", DECISION = "/decision", REVIEWS = GOVERNANCE + "/reviews";
    protected static final String SHORT_PASSWORD = "a".repeat(7), EIGHT_BYTES = "a".repeat(8);
    protected static final String EXACT_BYTES = "字".repeat(24), OVER_BYTES = EXACT_BYTES + "x";
    protected static final List<String> BAD_ROUTES = List.of("items", "/a//b", "/{id}/{id}", "/{1id}", "/a?q=b", "/a b");
    protected static final List<Integer> BAD_DURATIONS = List.of(-1, 0, 3651);
    protected static final List<Integer> INVALID_PAGES = List.of(-1, 0);
    protected static final List<Integer> VALID_SIZES = List.of(1, 199, 200);
    protected static final List<Integer> INVALID_SIZES = List.of(-1, 0, 201);
    protected static final int MIN_DAYS = 1, MAX_DAYS = 3650, VERSION = 1;
    protected static final Set<Long> EMPTY_APPS = Set.of();
    protected static final OperationInput READ = new OperationInput(API, PURPOSE, Method.GET, ROUTE, true);
    protected static final OperationInput OVERLAP = new OperationInput(OTHER, PURPOSE, Method.GET, CHANGED, true);
    protected static final OperationInput DISABLED = new OperationInput(API, PURPOSE, Method.GET, ROUTE, false);
    protected static final String MUTEX = "MUTUAL_EXCLUSION", USER_ROLE = "USER_ROLE";
    protected static final List<String> READ_PATHS = List.of(SELF, "/auth/permissions/" + PAGE,
            "/auth/api-permissions", "/auth/api-permissions/" + API);
    protected static final List<List<OperationInput>> BAD_CATALOGS = List.of(List.of(READ, READ), List.of(READ, OVERLAP));
    protected static final String MAX_OPERATION = "x".repeat(100), TOO_LONG_OPERATION = MAX_OPERATION + "x";
    protected static final String REJECT = "REJECT", APPROVE = "APPROVE", REVOKE = "REVOKE", KEEP = "KEEP";
    protected static final String KEPT = "KEPT", APPROVED = "APPROVED", REJECTED = "REJECTED";
    protected static final Instant PAST = Instant.EPOCH;
    protected final Instant later = Instant.now().truncatedTo(ChronoUnit.SECONDS).plus(1, ChronoUnit.DAYS);
    @Autowired protected IdentityUseCase identity;

    protected JsonNode importRows(int expected, GrantImportRow... data) throws Exception {
        return call(post(IMPORT), new GrantImportInput(List.of(data)), expected);
    }
    protected void assertDecision(String path, boolean allowed) throws Exception {
        assertThat(call(get(path).param("operation", API), null, OK).required("allowed").asBoolean()).isEqualTo(allowed);
    }
    protected String signIn(String username, String password, List<String> systems, int status) throws Exception {
        var body = exchange(post(SIGN_IN), new Requests.IdentityLogin(username, password, systems), status);
        return status == OK ? "Bearer " + body.required("accessToken").asText() : "";
    }
    protected long requestRole(String key, long id, int days, int status) throws Exception {
        return exchange(post(REQUEST).header("X-API-Key", key), new GlobalRequestInput(external, id, PURPOSE, days), status)
                .path("id").asLong();
    }
    protected String decide(long id, String action, Set<Long> applications, int status) throws Exception {
        return call(post(GOVERNANCE + "/" + id + DECISION),
                new GlobalDecisionInput(GovernanceDecision.valueOf(action), null, applications), status).path("status").asText();
    }
}
