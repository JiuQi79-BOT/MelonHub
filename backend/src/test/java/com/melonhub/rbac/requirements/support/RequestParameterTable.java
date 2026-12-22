package com.melonhub.rbac.requirements.support;

import com.melonhub.rbac.controller.AuthorizationController.*;
import com.melonhub.rbac.controller.ConsoleIdentityController;
import com.melonhub.rbac.dto.ApiCatalogContracts.*;
import com.melonhub.rbac.dto.AuthorizationContracts.*;
import com.melonhub.rbac.dto.Requests.*;
import java.util.*;
import java.util.function.IntFunction;
import java.util.stream.IntStream;

/**
 * 入口参数清单。先读下表，再读末尾的取值规则。上限来自需求和接口契约，
 * 不反射生产注解生成预期。每次只改变一项，业务授权和持久化由 HTTP 场景单独断言。
 */
public final class RequestParameterTable {
    private RequestParameterTable() {}

    private static final String CODE = "A1_.-";
    private static final String IDENTIFIER = "A1_.:-";
    private static final String WHEN = "2033-01-01T08:00:00Z";
    private static final String UUID = "01234567-89ab-cdef-0123-456789abcdef";
    private static final int LABEL = 100, DESCRIPTION = 500, BATCH = 500, SCOPE = 200;
    private static final int DEPARTMENTS = 100, RELATIONS = 1_000;
    private static final int DAYS = 3_650, PASSWORD = 72, ROLE_FUNCTIONS = 50;
    private static final List<String> ILLEGAL_CODES = List.of("a b", "a/b", "中文", "a?", "a\n");
    private static final List<String> ILLEGAL_IDENTIFIERS = List.of("-x", "_x", ".x", ":x", "a/b", "a b", "中文");
    private static final List<String> INVALID_MFA = List.of("12345", "1234567", "12345x", " 12345", "１２３４５６");

    public static final List<Body> BODIES = build();

    private static List<Body> build() {
        Body department = body("R1", DepartmentImportRow.class,
                text("name", LABEL), code(), optionalText("managerName", LABEL), optionalText("parentCode", 64));
        Body employee = body("R2a", UserImportRow.class, text("name", LABEL), text("externalId", LABEL),
                optionalText("email", 150), strings("departmentCodes", 0, DEPARTMENTS, 64),
                optionalText("position", LABEL), optionalText("telephone", 32));
        Body identity = body("R2a", IdentityUserRow.class, text("name", LABEL), text("username", 128),
                text("password", 256), optionalText("email", 150), ids("departmentIds", 0, DEPARTMENTS, false));
        Body grant = body("R8", GrantImportRow.class, text("externalId", LABEL), identifier("roleCode"), expiry());
        Body operation = body("R8", OperationInput.class, identifier("code"), text("name", LABEL),
                enumeration("method", "GET", "HEAD", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"),
                text("route", DESCRIPTION), flag("enabled", false),
                pattern("authorityCode", IDENTIFIER, 1, LABEL, true, ILLEGAL_IDENTIFIERS));

        return List.of(
            body("R1", Department.class, text("name", LABEL), code()),
            department, body("R1", DepartmentImport.class, rows("departments", department, false)),
            body("R2", User.class, text("name", LABEL), text("externalId", LABEL),
                    optionalText("email", 150), ids("departmentIds", 0, DEPARTMENTS, false)),
            body("R2", UserCreate.class, text("name", LABEL), text("externalId", LABEL), optionalText("email", 150),
                    ids("departmentIds", 0, DEPARTMENTS, false), length("identityPassword", 8, PASSWORD, true)),
            body("R2", Enabled.class, flag("enabled", false)),
            body("R2", IdentityPassword.class, required("password", 8, PASSWORD)),
            employee, body("R2a", UserImport.class, rows("users", employee, true)),
            identity, body("R2a", IdentityUserImport.class, rows("users", identity, false)),
            body("R3", Application.class, text("name", LABEL), code(),
                    optionalText("description", DESCRIPTION), optionalText("owner", LABEL)),
            body("R3", RateLimitUpdate.class, number("perSecond", 0, 100_000, true)),
            body("R4", ApiKey.class, text("name", LABEL), number("expiresInDays", 1, DAYS, true)),

            body("R6", RoleInput.class, identifier("code"), text("name", LABEL), optionalText("description", DESCRIPTION),
                    flag("enabled", false), ids("parentIds", 0, RELATIONS, false), ids("permissionIds", 0, RELATIONS, false)),
            body("R6", PermissionInput.class, id("parentId", true), identifier("code"), text("name", LABEL),
                    enumeration("kind", "LOGIN", "MENU", "PAGE", "BUTTON"), optionalText("route", DESCRIPTION),
                    number("sortOrder", 0, Integer.MAX_VALUE, true), flag("enabled", false)),
            body("R7", GrantInput.class, expiry()),
            body("R7", GrantSet.class, ids("roleIds", 0, BATCH, false)),
            grant, body("R8", GrantImportInput.class, rows("grants", grant, false)),
            operation, body("R8", ImportInput.class, number("version", 1, 1, false), rows("operations", operation, false)),
            body("R8", PermissionMapping.class, ids("permissionIds", 0, RELATIONS, false)),
            body("R9", IdentityLogin.class, text("username", 128), text("password", 256), strings("systems", 1, 20, 128)),
            body("R12", GlobalRequestInput.class, text("externalId", LABEL), id("roleId", false),
                    text("reason", DESCRIPTION), number("durationDays", 1, DAYS, true)),
            body("R13", GlobalReviewInput.class, id("userId", false), id("roleId", false), text("reason", DESCRIPTION)),
            body("R12/R13", GlobalDecisionInput.class, enumeration("decision", "APPROVE", "REJECT", "KEEP", "REVOKE"),
                    optionalText("comment", DESCRIPTION), positiveSet("applicationIds")),

            body("R15", Webhook.class, text("name", LABEL),
                    prefixed("url", "https://", 9, DESCRIPTION, List.of("ftp://host", "https://", "http://a b")),
                    pattern("secret", "a".repeat(16), 16, LABEL, true,
                            List.of("a".repeat(15)+" ", " "+"a".repeat(15), "a".repeat(15)+"中")),
                    strings("events", 1, 50, 64).reject(List.of("A"), List.of("a b"), List.of("a*"))
                            .accept(List.of("*"), List.of("a.b-c_1")), flag("enabled", true)),
            body("R20", Login.class, text("username", LABEL), text("password", LABEL), optionalText("mfaCode", 12)),
            body("R16", ConsoleIdentityController.Login.class, text("username", 128), text("password", LABEL),
                    mfa("mfaCode", true)),
            body("R17", MfaCode.class, mfa("code", false)),
            body("R17", MfaDisable.class, text("password", LABEL), mfa("code", false)),
            body("R18", AdminRoleCreate.class, adminRole("code"), text("name", LABEL),
                    optionalText("description", DESCRIPTION), strings("functions", 0, ROLE_FUNCTIONS, 64)),
            body("R18", AdminRoleUpdate.class, text("name", LABEL),
                    optionalText("description", DESCRIPTION), strings("functions", 0, ROLE_FUNCTIONS, 64)),
            body("R19", Account.class, username("username", false), optionalText("displayName", LABEL),
                    adminRole("role"), required("password", 12, LABEL), flag("enabled", true),
                    ids("applicationIds", 0, SCOPE, true), flag("allApplications", true), id("parentId", true),
                    username("parentUsername", true), kinds(), flag("allDepartments", true),
                    ids("departmentIds", 0, SCOPE, true)),
            body("R19", AccountUpdate.class, optionalText("displayName", LABEL), adminRole("role"),
                    flag("enabled", false), ids("applicationIds", 0, SCOPE, true), flag("allApplications", true),
                    id("parentId", true), username("parentUsername", true), kinds(), flag("allDepartments", true),
                    ids("departmentIds", 0, SCOPE, true)),
            body("R19", ConsoleScopeInput.class, enumeration("kind", "PLATFORM", "DEPARTMENT", "APPLICATION"),
                    id("targetId", true), ids("departmentIds", 1, SCOPE, true)),
            body("R23", PasswordChange.class, text("currentPassword", LABEL), required("newPassword", 12, LABEL)),
            body("R23", PasswordReset.class, required("password", 12, LABEL)),
            body("R25", AuditScopeInput.class, ids("departmentIds", 0, SCOPE, false)),
            body("R25", IdentityAuditWrite.class,
                    choice("requestId", UUID, false).reject("", UUID.substring(1), UUID+"0", UUID.replace('a', 'z')),
                    auditType("type"), auditType("objectType"), pattern("objectId", IDENTIFIER, 1, 200, false, ILLEGAL_CODES).accept("-id", "_id", ".id", ":id"),
                    text("target", DESCRIPTION), id("departmentId", true),
                    choice("before", Map.of(), true).accept(Map.of("a", 1)).reject("invalid"),
                    choice("after", Map.of(), true).accept(Map.of("b", 2)).reject("invalid")),
            body("R35", RuleInput.class, enumeration("scope", "USER_ROLE", "ROLE_PERMISSION"),
                    pattern("type", "CARDINALITY", 1, 64, false, List.of("1", "a", "A-b", "a b", "X.Y")),
                    sizes("params", 0, 20, false, RequestParameterTable::parameters), flag("enabled", false)),
            body("R35", SwitchInput.class, flag("enabled", false))
        );
    }

    public record Body(String requirement, Class<?> type, List<Field> fields) {
        public Map<String, Object> valid() {
            Map<String, Object> values = new LinkedHashMap<>();
            fields.forEach(f -> values.put(f.name(), f.normal()));
            return values;
        }
    }

    public record Probe(String label, Object value, boolean valid) {}
    public record Field(String name, Object normal, List<Probe> tests) {
        Field add(String label, Object value, boolean valid) {
            tests.add(new Probe(label, value, valid));
            return this;
        }
        Field accept(Object... values) {
            for (Object v : values) add("合法类别" + tests.size(), v, true);
            return this;
        }
        Field reject(Object... values) {
            for (Object v : values) add("非法类别" + tests.size(), v, false);
            return this;
        }
    }

    private static Body body(String id, Class<?> type, Field... fields) {
        return new Body(id, type, List.of(fields));
    }
    private static Field choice(String name, Object normal, boolean nullable) {
        return new Field(name, normal, new ArrayList<>()).add("null", null, nullable);
    }
    private static Field number(String name, int min, int max, boolean optional) {
        Field field = choice(name, min, optional);
        for (long n : java.util.stream.LongStream.of((long)min - 1, min, (long)min + 1, (long)max - 1, max, (long)max + 1).distinct().toArray()) {
            field.add("值=" + n, n, n >= min && n <= max);
        }
        return field.reject("非数字");
    }
    private static Field id(String name, boolean optional) {
        return choice(name, 1L, optional).accept(2L, Long.MAX_VALUE)
                .reject(-1L, 0L, "不存在", new java.math.BigInteger("9223372036854775808"));
    }
    private static Field flag(String name, boolean optional) {
        return choice(name, true, optional).accept(false).reject("未知");
    }
    private static Field enumeration(String name, String... values) {
        return choice(name, values[0], false).accept((Object[]) values).reject("", "unknown", "  ");
    }
    private static Field sizes(String name, int min, int max, boolean optional, IntFunction<Object> generator) {
        Field f = choice(name, generator.apply(Math.min(max, Math.max(min, 1))), optional);
        IntStream.of(0, min-1, min, min+1, max-1, max, max+1).filter(n -> n >= 0).distinct()
                .forEach(n -> f.add("长度=" + n, generator.apply(n), n >= min && n <= max));
        return f;
    }
    private static Field length(String name, int min, int max, boolean optional) {
        return sizes(name, min, max, optional, n -> "a".repeat(n));
    }
    private static Field required(String name, int min, int max) {
        return length(name, min, max, false).reject(" ".repeat(min), "\t".repeat(min));
    }
    private static Field text(String name, int max) { return required(name, 1, max); }
    private static Field optionalText(String name, int max) { return length(name, 0, max, true); }
    private static Field pattern(String name, String normal, int min, int max, boolean optional, List<String> illegal) {
        Field f = sizes(name, min, max, optional, n -> normal.substring(0, 1).repeat(n));
        return new Field(name, normal, f.tests()).reject(illegal.toArray());
    }
    private static Field prefixed(String name, String prefix, int min, int max, List<String> illegal) {
        return sizes(name, min, max, false,
                n -> n < prefix.length() ? "" : prefix + "a".repeat(n-prefix.length())).reject(illegal.toArray());
    }
    private static Field code() { return pattern("code", CODE, 1, 64, false, ILLEGAL_CODES); }
    private static Field identifier(String name) { return pattern(name, IDENTIFIER, 1, LABEL, false, ILLEGAL_IDENTIFIERS); }
    private static Field username(String name, boolean optional) {
        return pattern(name, "user-1", 3, LABEL, optional, List.of(".abc", "a/b", "a b", "中文人"));
    }
    private static Field adminRole(String name) {
        return pattern(name, "ADMIN", 2, 32, false, List.of("ab", "1B", "_A", "A-B", "A B"));
    }
    private static Field kinds() {
        return choice("kind", "MANAGER", true).accept("DEPARTMENT").reject("", "INVALID", "manager");
    }
    private static Field mfa(String name, boolean optional) {
        return choice(name, "000000", optional).accept("999999").reject(INVALID_MFA.toArray());
    }
    private static Field auditType(String name) {
        return pattern(name, "View", 1, 64, false, List.of("1x", "a ", "a:b", "_a"));
    }
    private static Field expiry() {
        return choice("expiresAt", WHEN, true).accept("1970-01-01T00:00:00Z").reject("非法日期", "2025-13-01");
    }
    private static Field positiveSet(String name) {
        return positiveElements(choice(name, List.of(1L), false).accept(List.of(), List.of(1L, 2L)));
    }
    private static Field positiveElements(Field f) {
        return f.accept(List.of(Long.MAX_VALUE)).reject(List.of(0), List.of(-1), Collections.singletonList(null));
    }
    private static Field ids(String name, int min, int max, boolean optional) {
        return positiveElements(sizes(name, min, max, optional, n -> IntStream.rangeClosed(1, n).boxed().toList()));
    }
    private static Field strings(String name, int min, int max, int itemLimit) {
        return sizes(name, min, max, false, n -> Collections.nCopies(n, "a"))
                .accept(List.of("a".repeat(itemLimit)))
                .reject(List.of("a".repeat(itemLimit+1)), List.of(""), List.of(" "), Collections.singletonList(null));
    }
    private static Field rows(String name, Body row, boolean perRowReport) {
        Field field = sizes(name, 1, BATCH, false, n -> Collections.nCopies(n, row.valid()));
        return field.add("空行", Collections.singletonList(null), perRowReport)
                .add("缺少必填列", List.of(Map.of()), perRowReport);
    }
    private static Object parameters(int size) {
        Map<String, Object> values = new LinkedHashMap<>();
        for (int i=0; i<size; i++) values.put("param" + i, i);
        return values;
    }
}
