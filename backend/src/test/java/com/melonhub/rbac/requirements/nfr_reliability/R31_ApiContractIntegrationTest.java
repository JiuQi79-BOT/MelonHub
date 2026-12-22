package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.fail;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import com.melonhub.rbac.CloudTestDatabaseGuard;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.AdminPrincipal;
import com.melonhub.rbac.security.Credentials;
import com.melonhub.rbac.service.port.console.AuthUseCase;
import com.melonhub.rbac.service.port.rbac.RbacUseCase;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * Guards the JSON contract the console and the Java SDK rely on. Every response is reduced to its shape (field
 * names, JSON types, the layout of date strings) and compared with the recorded file, so a persistence rewrite
 * cannot rename a field, turn a 0/1 into a boolean or change a date format unnoticed. Lists that hold rows from
 * other tests are narrowed to this fixture's rows first. After an intentional change, re-record with
 * {@code -Dcontract.update=true} and review the diff of the recorded file.
 * 对应需求：R31（见 doc/requirements.md）。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ActiveProfiles("test")
@ContextConfiguration(initializers = CloudTestDatabaseGuard.class)
public class R31_ApiContractIntegrationTest {
    private static final String KEEP = "GET /auth/me", REMOVED = "GET /auth/api-permissions";
    private static final String ADDED = "POST /auth/login";
    private static final String ORIGINAL = """
            {"roles":[{"id":"number","enabled":"boolean"}],"name":"string"}
            """;
    private static final String CHANGED = """
            {"roles":[{"id":"string","label":"string"}],"name":["string"]}
            """;
    private static final List<String> EXPECTED_CHANGES = List.of(
            REMOVED + ": no longer checked", KEEP + ".name: expected", KEEP + ".roles[].enabled: missing",
            KEEP + ".roles[].id: expected", KEEP + ".roles[].label: new field", ADDED + ": not recorded");
    private static final Path RECORDED = Path.of("src/test/resources/contract/api-shapes.json");
    private static final Pattern DATE = Pattern.compile("\\d{4}-\\d{2}-\\d{2}([T ]\\d{2}:\\d{2}.*)?");
    private static final Pattern NUMERIC_KEY = Pattern.compile("\\d+");
    private static final String PASSWORD = "Contract-Test-Passw0rd";
    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;

    private static final int UNIQUE_LENGTH = 10, KEY_DAYS = 90;
    private static final String ONE = "cd1-";
    private static final String TWO = "cd2-";
    private static final String EXTERNAL = "ext-";
    private static final String ALTERNATE = "-b";
    private static final String OPERATOR = "contract-";
    private static final String DEPT_ONE = "Contract One ";
    private static final String DEPT_TWO = "Contract Two ";
    private static final String ACTOR = "contract";
    private static final String APP_NAME = "Contract App ";
    private static final String APP_CODE = "ca-";
    private static final String DESCRIPTION = "contract fixture";
    private static final String OWNER = "owner";
    private static final String USER_ONE = "Contract User ";
    private static final String EMAIL = "u1@example.com";
    private static final String USER_TWO = "Contract Second ";
    private static final String HOOK_NAME = "Contract hook";
    private static final String HOOK_URL = "http://127.0.0.1:1/hook";
    private static final String KEY_LABEL = "second";
    private static final String NEW_USER = "Imported ";
    private static final String NEW_ID = "imp-";
    private static final String BAD_USER = "Broken ";
    private static final String BAD_ID = "bad-";
    private static final String MISSING_DEPT = "no-such-department-";
    private static final String AUTHORIZATION = "/api/admin/authorization";
    private static final String FIRST_PAGE = "&page=1&size=20";
    private static final String AUDIT_PAGE = "&page=1&size=50";

    @Autowired MockMvc mvc;
    @Value("${melonhub.admin-username}") String bootstrap;
    @Autowired ObjectMapper mapper;
    @Autowired RbacUseCase r;
    @Autowired AuthUseCase auth;

    private final Map<String, JsonNode> shapes = new TreeMap<>();
    private String bearer, apiKey;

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

    // ---- requests ----
    private MockHttpServletRequestBuilder business(MockHttpServletRequestBuilder request) { return request.header("X-API-Key", apiKey); }
    private JsonNode record(String label, MockHttpServletRequestBuilder request) throws Exception { return record(label, request, null, true, null); }
    private JsonNode record(String label, MockHttpServletRequestBuilder request, Predicate<JsonNode> keep) throws Exception {
        return record(label, request, null, true, keep);
    }
    private JsonNode record(String label, MockHttpServletRequestBuilder request, Object body, boolean console) throws Exception {
        return record(label, request, body, console, null);
    }
    private JsonNode record(String label, MockHttpServletRequestBuilder request, Object body, boolean console, Predicate<JsonNode> keep) throws Exception {
        if (console && bearer != null) request.header("Authorization", bearer);
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body));
        String text = mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode node = mapper.readTree(text);
        JsonNode kept = node;
        if (keep != null && node.isArray()) {
            ArrayNode rows = NODES.arrayNode();
            node.forEach(row -> { if (keep.test(row)) rows.add(row); });
            kept = rows;
        }
        shapes.put(label, shape(kept));
        return node;
    }
    private static Predicate<JsonNode> ids(long... ids) {
        TreeSet<Long> wanted = new TreeSet<Long>();
        for (long id : ids) wanted.add(id);
        return row -> wanted.contains(row.path("id").asLong());
    }

    // ---- shapes ----
    public static JsonNode shape(JsonNode node) {
        if (node == null || node.isMissingNode()) return TextNode.valueOf("absent");
        if (node.isNull()) return TextNode.valueOf("null");
        if (node.isBoolean()) return TextNode.valueOf("boolean");
        if (node.isIntegralNumber()) return TextNode.valueOf("integer");
        if (node.isNumber()) return TextNode.valueOf("decimal");
        if (node.isTextual()) {
            String text = node.asText();
            return TextNode.valueOf(DATE.matcher(text).matches() ? "datetime:" + text.replaceAll("\\d", "d") : "string");
        }
        if (node.isArray()) {
            ArrayNode array = NODES.arrayNode();
            JsonNode merged = null;
            for (JsonNode item : node) merged = merged == null ? shape(item) : merge(merged, shape(item));
            if (merged != null) array.add(merged);
            return array;
        }
        TreeMap<String, JsonNode> fields = new TreeMap<String, JsonNode>();
        node.fields().forEachRemaining(e -> {
            String key = NUMERIC_KEY.matcher(e.getKey()).matches() ? "<number>" : e.getKey();
            JsonNode value = key.equals("exportedAt") && e.getValue().isTextual()
                    ? instantShape(e.getValue()) : shape(e.getValue());
            fields.merge(key, value, R31_ApiContractIntegrationTest::merge);
        });
        ObjectNode object = NODES.objectNode();
        fields.forEach(object::set);
        return object;
    }

    private static JsonNode instantShape(JsonNode node) {
        if (!node.asText().endsWith("Z")) return shape(node);
        try {
            // Instant.toString() 会省略末尾零组。导出字段契约是 UTC ISO 时间。
            java.time.Instant.parse(node.asText());
            return TextNode.valueOf("instant:utc");
        } catch (java.time.format.DateTimeParseException invalid) {
            return shape(node);
        }
    }

    static JsonNode merge(JsonNode a, JsonNode b) {
        if (a.equals(b)) return a;
        if (a.isObject() && b.isObject()) {
            TreeSet<String> names = new TreeSet<String>();
            a.fieldNames().forEachRemaining(names::add);
            b.fieldNames().forEachRemaining(names::add);
            ObjectNode object = NODES.objectNode();
            for (String name : names) {
                JsonNode left = a.has(name) ? a.get(name) : TextNode.valueOf("absent");
                JsonNode right = b.has(name) ? b.get(name) : TextNode.valueOf("absent");
                object.set(name, merge(left, right));
            }
            return object;
        }
        if (a.isArray() && b.isArray()) {
            if (a.isEmpty()) return b;
            if (b.isEmpty()) return a;
            return NODES.arrayNode().add(merge(a.get(0), b.get(0)));
        }
        if (a.isTextual() && b.isTextual()) {
            TreeSet<String> kinds = new TreeSet<String>(List.of(a.asText().split("\\|")));
            kinds.addAll(List.of(b.asText().split("\\|")));
            return TextNode.valueOf(String.join("|", kinds));
        }
        // A container that is sometimes null or a scalar.
        ArrayList<JsonNode> choices = new ArrayList<JsonNode>();
        for (JsonNode side : new JsonNode[] {a, b}) {
            if (side.has("oneOf")) side.get("oneOf").forEach(choices::add); else choices.add(side);
        }
        choices.sort((x, y) -> x.toString().compareTo(y.toString()));
        ObjectNode union = NODES.objectNode();
        ArrayNode list = union.putArray("oneOf");
        choices.stream().distinct().forEach(list::add);
        return union;
    }

    // ---- recording ----
    private void compare() throws Exception {
        ObjectNode actual = NODES.objectNode();
        shapes.forEach(actual::set);
        if (Boolean.getBoolean("contract.update")) {
            Files.createDirectories(RECORDED.getParent());
            if (Files.exists(RECORDED)) {
                JsonNode known = mapper.readTree(Files.readString(RECORDED)).get("identityContracts");
                if (known != null) ((ObjectNode)actual).set("identityContracts",known);
            }
            Files.writeString(RECORDED, mapper.writerWithDefaultPrettyPrinter().writeValueAsString(actual) + System.lineSeparator());
            return;
        }
        JsonNode expected = mapper.readTree(Files.readString(RECORDED));
        // 同一快照里的统一身份 HTTP 契约由 R39 在两套网络栈上校验。
        ((ObjectNode) expected).remove("identityContracts");
        List<String> problems = compareContracts(expected, actual);
        if (!problems.isEmpty())
            fail("API response shapes changed (re-record with -Dcontract.update=true if intended):\n  " + String.join("\n  ", problems));
    }

    @Test void detectsMissingOperationsAndNestedShapeChanges() throws Exception {
        ObjectNode before = NODES.objectNode(), after = NODES.objectNode();
        before.set(KEEP, mapper.readTree(ORIGINAL));
        before.set(REMOVED, NODES.arrayNode());
        after.set(KEEP, mapper.readTree(CHANGED));
        after.set(ADDED, NODES.objectNode());
        assertThat(compareContracts(before, before.deepCopy())).isEmpty();
        List<String> differences = compareContracts(before, after);
        assertThat(differences).hasSize(EXPECTED_CHANGES.size());
        for (String change : EXPECTED_CHANGES) {
            assertThat(differences).anyMatch(message -> message.startsWith(change));
        }
    }

    private static List<String> compareContracts(JsonNode expected, JsonNode actual) {
        List<String> problems = new ArrayList<>();
        TreeSet<String> labels = new TreeSet<String>();
        expected.fieldNames().forEachRemaining(labels::add);
        actual.fieldNames().forEachRemaining(labels::add);
        for (String label : labels) {
            JsonNode want = expected.get(label), got = actual.get(label);
            if (want == null) problems.add(label + ": not recorded");
            else if (got == null) problems.add(label + ": no longer checked");
            else differences(label, want, got, problems);
        }
        return problems;
    }

    private static void differences(String path, JsonNode want, JsonNode got, List<String> problems) {
        if (want.equals(got)) return;
        if (want.isObject() && got.isObject() && !want.has("oneOf") && !got.has("oneOf")) {
            TreeSet<String> names = new TreeSet<String>();
            want.fieldNames().forEachRemaining(names::add);
            got.fieldNames().forEachRemaining(names::add);
            for (String name : names) {
                if (!got.has(name)) problems.add(path + "." + name + ": missing (was " + want.get(name) + ")");
                else if (!want.has(name)) problems.add(path + "." + name + ": new field " + got.get(name));
                else differences(path + "." + name, want.get(name), got.get(name), problems);
            }
            return;
        }
        if (want.isArray() && got.isArray() && !want.isEmpty() && !got.isEmpty()) {
            differences(path + "[]", want.get(0), got.get(0), problems);
            return;
        }
        problems.add(path + ": expected " + want + " but was " + got);
    }
}
