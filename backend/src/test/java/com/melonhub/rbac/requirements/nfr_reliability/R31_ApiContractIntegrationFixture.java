package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.fail;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import com.melonhub.rbac.CloudTestDatabaseGuard;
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
public abstract class R31_ApiContractIntegrationFixture {
    protected static final String KEEP = "GET /auth/me", REMOVED = "GET /auth/api-permissions";
    protected static final String ADDED = "POST /auth/login";
    protected static final String ORIGINAL = """
            {"roles":[{"id":"number","enabled":"boolean"}],"name":"string"}
            """;
    protected static final String CHANGED = """
            {"roles":[{"id":"string","label":"string"}],"name":["string"]}
            """;
    protected static final List<String> EXPECTED_CHANGES = List.of(
            REMOVED + ": no longer checked", KEEP + ".name: expected", KEEP + ".roles[].enabled: missing",
            KEEP + ".roles[].id: expected", KEEP + ".roles[].label: new field", ADDED + ": not recorded");
    protected static final Path RECORDED = Path.of("src/test/resources/contract/api-shapes.json");
    protected static final Pattern DATE = Pattern.compile("\\d{4}-\\d{2}-\\d{2}([T ]\\d{2}:\\d{2}.*)?");
    protected static final Pattern NUMERIC_KEY = Pattern.compile("\\d+");
    protected static final String PASSWORD = "Contract-Test-Passw0rd";
    protected static final JsonNodeFactory NODES = JsonNodeFactory.instance;

    protected static final int UNIQUE_LENGTH = 10, KEY_DAYS = 90;
    protected static final String ONE = "cd1-";
    protected static final String TWO = "cd2-";
    protected static final String EXTERNAL = "ext-";
    protected static final String ALTERNATE = "-b";
    protected static final String OPERATOR = "contract-";
    protected static final String DEPT_ONE = "Contract One ";
    protected static final String DEPT_TWO = "Contract Two ";
    protected static final String ACTOR = "contract";
    protected static final String APP_NAME = "Contract App ";
    protected static final String APP_CODE = "ca-";
    protected static final String DESCRIPTION = "contract fixture";
    protected static final String OWNER = "owner";
    protected static final String USER_ONE = "Contract User ";
    protected static final String EMAIL = "u1@example.com";
    protected static final String USER_TWO = "Contract Second ";
    protected static final String HOOK_NAME = "Contract hook";
    protected static final String HOOK_URL = "http://127.0.0.1:1/hook";
    protected static final String KEY_LABEL = "second";
    protected static final String NEW_USER = "Imported ";
    protected static final String NEW_ID = "imp-";
    protected static final String BAD_USER = "Broken ";
    protected static final String BAD_ID = "bad-";
    protected static final String MISSING_DEPT = "no-such-department-";
    protected static final String AUTHORIZATION = "/api/admin/authorization";
    protected static final String FIRST_PAGE = "&page=1&size=20";
    protected static final String AUDIT_PAGE = "&page=1&size=50";

    @Autowired MockMvc mvc;
    @Value("${melonhub.admin-username}") String bootstrap;
    @Autowired ObjectMapper mapper;
    @Autowired RbacUseCase r;
    @Autowired AuthUseCase auth;

    protected final Map<String, JsonNode> shapes = new TreeMap<>();
    protected String bearer, apiKey;

    // ---- requests ----
    protected MockHttpServletRequestBuilder business(MockHttpServletRequestBuilder request) { return request.header("X-API-Key", apiKey); }
    protected JsonNode record(String label, MockHttpServletRequestBuilder request) throws Exception { return record(label, request, null, true, null); }
    protected JsonNode record(String label, MockHttpServletRequestBuilder request, Predicate<JsonNode> keep) throws Exception {
        return record(label, request, null, true, keep);
    }
    protected JsonNode record(String label, MockHttpServletRequestBuilder request, Object body, boolean console) throws Exception {
        return record(label, request, body, console, null);
    }
    protected JsonNode record(String label, MockHttpServletRequestBuilder request, Object body, boolean console, Predicate<JsonNode> keep) throws Exception {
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
    protected static Predicate<JsonNode> ids(long... ids) {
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

    protected static JsonNode instantShape(JsonNode node) {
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
    protected void compare() throws Exception {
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

    protected static List<String> compareContracts(JsonNode expected, JsonNode actual) {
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

    protected static void differences(String path, JsonNode want, JsonNode got, List<String> problems) {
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
