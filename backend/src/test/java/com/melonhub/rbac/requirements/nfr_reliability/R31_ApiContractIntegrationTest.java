package com.melonhub.rbac.requirements.nfr_reliability;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.AdminPrincipal;
import com.melonhub.rbac.security.Credentials;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R31_ApiContractIntegrationTest extends R31_ApiContractIntegrationFixture {
    @DisplayName("R31 核心接口 JSON 响应结构与 api-shapes.json 契约一致")
    @Test void responseShapesMatchTheRecordedContract() throws Exception {
        String s = Credentials.token().substring(0, UNIQUE_LENGTH);
        String code1 = ONE + s, code2 = TWO + s, external = EXTERNAL + s, external2 = external + ALTERNATE, operator = OPERATOR + s;
        long d1 = r.department(new Requests.Department(DEPT_ONE + s, code1), null, ACTOR);
        long d2 = r.department(new Requests.Department(DEPT_TWO + s, code2), null, ACTOR);

        auth.createAccount(new Requests.Account(operator, null, AdminPrincipal.SUPER_ADMIN, PASSWORD, true, null),
                auth.principal(bootstrap));
        JsonNode login = record("POST /api/auth/login", post("/api/auth/login"), Map.of("username", operator, "password", PASSWORD), false);
        bearer = "Bearer " + login.get("token").asText();
        record("GET /api/auth/me", get("/api/auth/me"));
        record("GET /api/health", get("/api/health"));

        JsonNode created = record("POST /api/admin/applications", post("/api/admin/applications"),
                new Requests.Application(APP_NAME + s, APP_CODE + s, DESCRIPTION, OWNER), true);
        long a1 = created.get("id").asLong();
        apiKey = created.get("apiKey").asText();

        long u1 = r.user(new Requests.User(USER_ONE + s, external, EMAIL, List.of(d1, d2)), null, ACTOR);
        long u2 = r.user(new Requests.User(USER_TWO + s, external2, "", List.of(d1)), null, ACTOR);
        JsonNode hook = record("POST /api/admin/applications/{id}/webhooks", post("/api/admin/applications/" + a1 + "/webhooks"),
                new Requests.Webhook(HOOK_NAME, HOOK_URL, null, List.of("*"), true), true);

        // ---- organisation and applications ----
        record("GET /api/admin/departments", get("/api/admin/departments"), ids(d1, d2));
        record("GET /api/admin/applications", get("/api/admin/applications"), ids(a1));
        record("POST /api/admin/applications/{id}/keys", post("/api/admin/applications/" + a1 + "/keys"), new Requests.ApiKey(KEY_LABEL, KEY_DAYS), true);
        record("GET /api/admin/applications/{id}/keys", get("/api/admin/applications/" + a1 + "/keys"));
        record("GET /api/admin/users", get("/api/admin/users?keyword=" + s + FIRST_PAGE));
        record("GET /api/admin/users/export", get("/api/admin/users/export?keyword=" + s));
        record("POST /api/admin/users/import", post("/api/admin/users/import"), new Requests.UserImport(List.of(
                new Requests.UserImportRow(NEW_USER + s, NEW_ID + s, "", List.of(code1)),
                new Requests.UserImportRow(BAD_USER + s, BAD_ID + s, "", List.of(MISSING_DEPT + s)))), true);

        String root = AUTHORIZATION;
        record("GET /api/admin/authorization/roles", get(root + "/roles"));
        record("GET /api/admin/authorization/applications/{app}/permissions", get(root + "/applications/" + a1 + "/permissions"));
        record("GET /api/admin/authorization/users/{user}/roles", get(root + "/users/" + u1 + "/roles"));
        record("GET /api/admin/authorization/users/{user}/applications/{app}/permissions",
                get(root + "/users/" + u1 + "/applications/" + a1 + "/permissions"));
        record("GET /api/admin/authorization/constraints", get(root + "/constraints"));

        // ---- business API ----
        record("GET /api/v1/departments", business(get("/api/v1/departments")), ids(d1, d2));
        record("GET /api/v1/departments/{dept}/users", business(get("/api/v1/departments/" + d1 + "/users")));
        record("GET /api/admin/applications/{id}/webhooks", get("/api/admin/applications/" + a1 + "/webhooks"));
        record("GET /api/admin/webhooks/{id}/deliveries", get("/api/admin/webhooks/" + hook.get("id").asLong() + "/deliveries"));

        // ---- console, audit and accounts ----
        record("GET /api/admin/search", get("/api/admin/search?q=" + s));
        record("GET /api/admin/system/status", get("/api/admin/system/status"));
        record("GET /api/admin/audit", get("/api/admin/audit?applicationId=" + a1 + AUDIT_PAGE));
        record("GET /api/admin/audit/export", get("/api/admin/audit/export?applicationId=" + a1));
        record("GET /api/admin/accounts", get("/api/admin/accounts"), row -> operator.equals(row.path("username").asText()));

        compare();
    }
}
