package com.melonhub.rbac.requirements.a_org_app;

import com.melonhub.rbac.dto.Requests.DepartmentImportRow;
import com.melonhub.rbac.dto.Requests.UserImportRow;
import java.io.File;
import java.util.Optional;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionInput;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind;
import com.melonhub.rbac.dto.AuthorizationContracts.RoleInput;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.requirements.support.SecurityIntegrationSupport;
import com.melonhub.rbac.service.port.authorization.AuthorizationUseCase;
import java.nio.file.Path;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.transaction.TestTransaction;

@EnabledIfSystemProperty(named = "melonhub.employee-import.rehearsal", matches = "true")
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "server.address=127.0.0.1")
@TestPropertySource(properties = "spring.transaction.default-timeout=1200s")
class SourceOrganizationImportHttpIntegrationTest extends SecurityIntegrationSupport {
    private static final Path SOURCE = Path.of("..", ".local", "preflight", "employee-import-preview.json");
    private static final int DEPARTMENT_COUNT = 112, DEPARTMENTS_WITH_MANAGERS = 111, CHILD_DEPARTMENTS = 110;
    private static final int EMPLOYEE_COUNT = 10_000, BATCH_SIZE = 500, TEACHER_COUNT = 190, STUDENT_COUNT = 9810;
    private static final String ORGANIZATION_PATH = "/api/admin/departments/import", PROFILE_PATH = "/api/admin/users/import";
    private static final String GRANT_PATH = "/api/admin/authorization/role-grants/import";
    private static final String TEACHER = "teacher", STUDENT = "student", ACTOR = "test";
    private static final String LOGIN_CODE = "rehearsal.login", LOGIN_NAME = "课程登录";
    private static final Duration HTTP_TIMEOUT = Duration.ofSeconds(30);
    @Autowired AuthorizationUseCase authorization;
    @LocalServerPort int port;
    private final boolean commit = Boolean.getBoolean("melonhub.employee-import.rehearsal.commit");
    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    // 回滚演练把 20 批用户及其授权和重复导入放在同一测试事务内。
    @org.springframework.transaction.annotation.Transactional(timeout = 1200)
    void rehearsesAllSourceRowsAndRepeatsWithoutDuplicates() throws Exception {
        File file = SOURCE.toFile();
        JsonNode input = mapper.readTree(file);
        List<JsonNode> departments = rows(input.get("departments"));
        List<JsonNode> employees = rows(input.get("employees"));
        assertThat(departments).hasSize(DEPARTMENT_COUNT);
        assertThat(employees).hasSize(EMPLOYEE_COUNT);
        assertThat(input.get("unresolved").size()).isZero();
        String actor = login(account("ADMIN", null));
        setupCourseRoles();
        if (commit) {
            assertThat(System.getenv("TEST_DB_TARGET")).isEqualTo("local");
            assertThat(Integer.parseInt(System.getenv("LOCAL_DB_PORT"))).isGreaterThanOrEqualTo(1024).isNotEqualTo(3306);
            assertThat(count("select count(*) from departments where code like 'src-%'")).isZero();
            TestTransaction.flagForCommit();
            TestTransaction.end();
        }

        HashMap<String, String> codes = new HashMap<String, String>();
        departments.forEach(row -> codes.put(row.get("name").asText(), row.get("code").asText()));
        List<DepartmentImportRow> departmentRows = departments.stream().map(row -> new Requests.DepartmentImportRow(
                row.get("name").asText(), row.get("code").asText(), row.get("manager").asText(),
                codes.get(row.get("parentName").asText(null)))).toList();
        assertThat(send(actor, ORGANIZATION_PATH, new Requests.DepartmentImport(departmentRows)).get("created").asInt()).isEqualTo(DEPARTMENT_COUNT);
        assertThat(send(actor, ORGANIZATION_PATH, new Requests.DepartmentImport(departmentRows)).get("created").asInt()).isZero();

        HashMap<String, Integer> counts = new HashMap<String, Integer>();
        for (int start = 0; start < employees.size(); start += BATCH_SIZE) {
            List<JsonNode> batch = employees.subList(start, start + BATCH_SIZE);
            List<UserImportRow> profiles = batch.stream().map(row -> new Requests.UserImportRow(
                    row.get("name").asText(), row.get("externalId").asText(), null,
                    rows(row.get("departmentCodes")).stream().map(JsonNode::asText).toList(),
                    row.get("position").asText(), row.get("telephone").asText())).toList();
            List<Map<String, String>> grants = batch.stream().map(row -> {
                String role = row.get("courseRoleCode").asText();
                counts.merge(role, 1, Integer::sum);
                return Map.of("externalId", row.get("externalId").asText(), "roleCode", role);
            }).toList();
            JsonNode profileResponse = send(actor, PROFILE_PATH, new Requests.UserImport(profiles));
            assertThat(profileResponse.get("failed").size()).as("profile batch %d", start / BATCH_SIZE).isZero();
            assertThat(profileResponse.get("created").asInt()).isEqualTo(BATCH_SIZE);
            JsonNode grantResponse = send(actor, GRANT_PATH, Map.of("grants", grants));
            assertThat(grantResponse.get("created").asInt()).isEqualTo(BATCH_SIZE);
            assertThat(send(actor, GRANT_PATH, Map.of("grants", grants)).get("unchanged").asInt()).isEqualTo(BATCH_SIZE);
            if (commit && start == 0) {
                JsonNode retry = send(actor, PROFILE_PATH, new Requests.UserImport(profiles));
                assertThat(retry.get("created").asInt()).isZero();
                assertThat(retry.get("updated").asInt()).isEqualTo(BATCH_SIZE);
                assertThat(retry.get("failed").size()).isZero();
            }
        }
        assertThat(counts).isEqualTo(Map.of(TEACHER, TEACHER_COUNT, STUDENT, STUDENT_COUNT));
        assertThat(count("select count(*) from departments where code like 'src-%' and manager_name is not null")).isEqualTo(DEPARTMENTS_WITH_MANAGERS);
        assertThat(count("select count(*) from departments d join departments p on d.parent_id=p.id where d.code like 'src-%'")).isEqualTo(CHILD_DEPARTMENTS);
        assertThat(count("""
                select count(*) from memberships m join departments d on d.id=m.department_id
                join users u on u.id=m.user_id
                where d.code like 'src-%' and u.position is not null and u.telephone is not null
                """)).isEqualTo(EMPLOYEE_COUNT);
        assertThat(count("""
                select count(*) from global_role_grants g join global_roles r on r.id=g.role_id
                join users u on u.id=g.user_id where r.code='teacher' and u.position is not null
                """)).isEqualTo(TEACHER_COUNT);
        assertThat(count("""
                select count(*) from global_role_grants g join global_roles r on r.id=g.role_id
                join users u on u.id=g.user_id where r.code='student' and u.position is not null
                """)).isEqualTo(STUDENT_COUNT);
    }

    private void setupCourseRoles() {
        long firstPermission = authorization.savePermission(a1, null,
                new PermissionInput(null, LOGIN_CODE, LOGIN_NAME, PermissionKind.LOGIN, null, 0, true), ACTOR).id();
        for (String code : List.of(STUDENT, TEACHER)) {
            Optional<com.melonhub.rbac.dto.AuthorizationContracts.Role> existing = authorization.roles().stream().filter(role -> role.code().equals(code)).findFirst();
            authorization.saveRole(existing.map(role -> role.id()).orElse(null),
                    new RoleInput(code, code, "", true, Set.of(), Set.of(firstPermission)), ACTOR);
        }
    }

    private JsonNode send(String token, String endpoint, Object body) throws Exception {
        if (commit) {
            HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + endpoint))
                    .timeout(HTTP_TIMEOUT).header("Authorization", token)
                    .header("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                    .POST(HttpRequest.BodyPublishers.ofByteArray(mapper.writeValueAsBytes(body))).build();
            HttpResponse<byte[]> response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
            assertThat(response.statusCode()).as("HTTP response from %s", endpoint).isEqualTo(200);
            return mapper.readTree(response.body());
        }
        MockHttpServletResponse response = mvc.perform(post(endpoint).header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(json(body))).andReturn().getResponse();
        assertThat(response.getStatus()).as("HTTP response from %s", endpoint).isEqualTo(200);
        return mapper.readTree(response.getContentAsByteArray());
    }

    private int count(String sql) {
        return db.queryForObject(sql, Integer.class);
    }

    private static List<JsonNode> rows(JsonNode node) {
        return StreamSupport.stream(node.spliterator(), false).toList();
    }
}
