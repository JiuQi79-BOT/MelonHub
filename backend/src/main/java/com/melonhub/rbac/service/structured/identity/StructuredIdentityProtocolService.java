package com.melonhub.rbac.service.structured.identity;

import com.fasterxml.jackson.core.JsonParser;
import com.melonhub.rbac.dto.ApiCatalogContracts.Decision;
import com.melonhub.rbac.dto.AuthorizationContracts.EffectivePermissions;
import com.melonhub.rbac.identity.IdentityTokenService.Claims;
import com.melonhub.rbac.service.port.identity.IdentitySessionStore.CredentialRow;
import com.melonhub.rbac.service.port.identity.IdentitySessionStore.UserRow;
import java.util.Set;
import java.util.TreeSet;

import com.melonhub.rbac.service.port.identity.IdentityProtocolUseCase;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.melonhub.rbac.dao.AuthorizationStore;
import com.melonhub.rbac.service.port.identity.CourseAuditStore;
import com.melonhub.rbac.service.port.identity.IdentityDirectoryStore;
import com.melonhub.rbac.service.port.identity.IdentitySessionStore;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.port.error.ApiException;
import com.melonhub.rbac.identity.IdentityTokenService;
import com.melonhub.rbac.security.Credentials;
import com.melonhub.rbac.service.port.authorization.ApiCatalogUseCase;
import com.melonhub.rbac.service.port.authorization.AuthorizationUseCase;
import com.melonhub.rbac.service.port.common.ApplicationKeyAuthenticator;
import com.melonhub.rbac.service.port.identity.IdentityUseCase;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.beans.factory.annotation.Value;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Implements the public identity contract against the signed-in user's single target application. */
@Service
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "structured", matchIfMissing = true)
@Transactional(readOnly = true)
public class StructuredIdentityProtocolService implements IdentityProtocolUseCase {
    private static final String COURSE = "course-project-management";
    private static final java.util.Set<String> COURSE_UI_PERMISSIONS = java.util.Set.of(
            "MCO", "MTR", "MTE", "MLG", "MCOR", "MCOE", "MCOD", "MCOT", "MTRC", "MTRE",
            "MTRD", "MTRM", "MTEC", "MTEE", "MTED", "MTEL");
    private static final java.util.Set<String> COURSE_AUTHORITIES = java.util.Set.of(
            "TC", "TE", "TD", "TCM", "CV", "CR", "CRS", "CE", "CD", "CC", "CTM", "TV", "TEC", "TEE", "TED", "AV", "UL");
    private final IdentitySessionStore identities;
    private final IdentitySessionStore sessions;
    private final IdentityDirectoryStore directory;
    private final CourseAuditStore courseAudits;
    private final AuthorizationStore authorizations;
    private final AuthorizationUseCase authorization;
    private final ApiCatalogUseCase catalog;
    private final IdentityTokenService tokens;
    private final ApplicationKeyAuthenticator auth;
    private final IdentityUseCase legacy;
    private final PasswordEncoder passwords;
    private final boolean courseGlobalEnabled;
    private final ObjectMapper json;

    public StructuredIdentityProtocolService(IdentitySessionStore identities, IdentitySessionStore sessions, IdentityDirectoryStore directory,
                                   CourseAuditStore courseAudits, AuthorizationStore authorizations,
                                   AuthorizationUseCase authorization, ApiCatalogUseCase catalog,
                                   IdentityTokenService tokens, ObjectMapper json, ApplicationKeyAuthenticator auth,
                                   IdentityUseCase legacy, PasswordEncoder passwords,
                                   @Value("${melonhub.identity.course-global-enabled:false}") boolean courseGlobalEnabled) {
        this.identities = identities;
        this.sessions = sessions;
        this.directory = directory;
        this.courseAudits = courseAudits;
        this.authorizations = authorizations;
        this.authorization = authorization;
        this.catalog = catalog;
        this.tokens = tokens;
        this.auth = auth;
        this.legacy = legacy;
        this.passwords = passwords;
        this.courseGlobalEnabled = courseGlobalEnabled;
        this.json = json.copy().configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true);
    }

    @Transactional
    public Map<String, Object> login(Requests.IdentityLogin body) {
        if (new java.util.HashSet<>(body.systems()).size() != body.systems().size()) {
            throw ApiException.bad("systems 不能包含重复的目标系统");
        }
        if (body.systems().equals(List.of(COURSE)) && isLegacyCourse()) {
            return legacy.login(body.username(), body.password(), body.systems());
        }
        CredentialRow credential = sessions.credential(body.username()).orElseThrow(ApiException::unauthorized);
        if (body.password().getBytes(StandardCharsets.UTF_8).length > 72
                || !passwords.matches(body.password(), credential.passwordHash())) throw ApiException.unauthorized();
        for (String application : body.systems()) {
            long id = authorizations.applicationId(application).orElseThrow(() -> ApiException.forbidden("未获授权登录目标应用"));
            requireLogin(credential.userId(), id);
        }
        Instant now = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        String token = tokens.issue(credential.username(), body.systems(), now);
        String primary = body.systems().get(0);
        Claims claims = tokens.verify(token, primary);
        if (!sessions.createSession(Credentials.hash(token), credential, primary, claims.expiresAt())) {
            throw ApiException.unauthorized();
        }
        return Map.of("accessToken", token, "tokenType", "Bearer", "expiresIn", claims.expiresAt().getEpochSecond() - now.getEpochSecond());
    }

    @Transactional
    public void logout(String header) {
        session(header);
        sessions.revokeSession(Credentials.hash(token(header)), Instant.now());
    }

    public Map<String, Object> currentUser(String header, String application) {
        Target target = target(header, application);
        if (target.legacy()) return legacy.currentUser(header);
        List<String> roles = authorization.assignedRoleCodes(target.user().id(), target.applicationId());
        TreeSet<String> allPermissions = new java.util.TreeSet<String>();
        EffectivePermissions effective = authorization.effectivePermissions(target.user().id(), target.applicationId());
        effective.direct().stream().filter(permission -> isUiPermission(target, permission)).forEach(permission -> allPermissions.add(permission.code()));
        effective.inherited().stream().filter(permission -> isUiPermission(target, permission)).forEach(permission -> allPermissions.add(permission.code()));
        LinkedHashMap<String, Object> response = new LinkedHashMap<String, Object>();
        response.put("subject", target.user().externalId());
        response.put("roles", List.copyOf(roles));
        response.put("permissions", List.copyOf(allPermissions));
        response.put("name", target.user().name());
        response.put("no", target.user().externalId());
        return response;
    }

    public Map<String, Object> checkUiPermission(String header, String application, String permission) {
        Target target = target(header, application);
        if (target.legacy()) return Map.of("allowed", legacy.checkPermission(header, permission).get("allowed"));
        EffectivePermissions effective = authorization.effectivePermissions(target.user().id(), target.applicationId());
        return Map.of("allowed", java.util.stream.Stream.concat(effective.direct().stream(), effective.inherited().stream())
                .anyMatch(p -> p.code().equals(permission) && isUiPermission(target, p)));
    }

    public Map<String, Object> checkApiPermission(String header, String application, String operationId) {
        Target target = target(header, application);
        if (target.legacy()) return legacy.checkApiPermission(header, operationId);
        if (COURSE.equals(target.applicationCode()) && !COURSE_AUTHORITIES.contains(operationId)) {
            throw new ApiException(org.springframework.http.HttpStatus.NOT_FOUND, "API_OPERATION_NOT_FOUND", "没有找到对应的 API 操作");
        }
        Decision decision = catalog.decideAuthorityCode(target.user().id(), target.applicationId(), operationId);
        return Map.of("operationId", operationId, "allowed", decision.allowed());
    }

    public Map<String, Object> lookupUser(String header, String application, String userId) {
        Target target = target(header, application);
        if (target.legacy()) return legacy.lookupUser(header, userId);
        if (!catalog.decideAuthorityCode(target.user().id(), target.applicationId(), "UL").allowed()) {
            throw ApiException.forbidden("没有查询统一身份用户的权限");
        }
        UserRow user = sessions.userByExternalId(userId).orElseThrow(() -> ApiException.missing("统一身份认证系统中没有找到该用户"));
        return Map.of("userId", user.externalId(), "no", user.externalId(), "name", user.name());
    }

    public Map<String, Object> apiPermissions(String header, String application) {
        Target target = target(header, application);
        if (target.legacy()) {
            return Map.of("operationIds", identities.permissions(target.user().id(), target.applicationCode()).stream()
                    .filter(COURSE_AUTHORITIES::contains).toList());
        }
        List<String> codes = catalog.allowedAuthorityCodes(target.user().id(), target.applicationId());
        if (COURSE.equals(target.applicationCode())) codes = codes.stream().filter(COURSE_AUTHORITIES::contains).toList();
        return Map.of("operationIds", codes);
    }

    /** 全局模式组织目录仍使用已发布的 ORG_VIEW 功能码。 */
    public Map<String, Object> departments(String header, String application, String keyword, Long parentId,
                                            int page, int pageSize) {
        Target target = target(header, application);
        if (target.legacy()) return legacy.departments(header, keyword, parentId, page, pageSize);
        requireOrganizationRead(target);
        List<LinkedHashMap<String, Object>> items = directory.departments(keyword, parentId, page, pageSize).stream().map(row -> {
            LinkedHashMap<String, Object> item = new LinkedHashMap<String, Object>();
            item.put("id", row.id());
            item.put("code", row.code());
            item.put("name", row.name());
            item.put("parentId", row.parentId());
            item.put("hasChildren", row.hasChildren());
            return item;
        }).toList();
        return page(page, pageSize, directory.departmentCount(keyword, parentId), items);
    }

    /** 部门选择仅作为目录查询参数，目录读取不改变用户当前部门或应用权限。 */
    public Map<String, Object> departmentUsers(String header, String application, long departmentId, String keyword,
                                                int page, int pageSize) {
        Target target = target(header, application);
        if (target.legacy()) return legacy.departmentUsers(header, departmentId, keyword, page, pageSize);
        requireOrganizationRead(target);
        if (!directory.departmentExists(departmentId)) {
            throw new ApiException(org.springframework.http.HttpStatus.NOT_FOUND, "IDENTITY_DEPARTMENT_NOT_FOUND",
                    "统一身份认证系统中没有找到该部门。");
        }
        List<? extends Map<String, ?>> items = directory.departmentUsers(departmentId, keyword, page, pageSize).stream()
                .map(row -> Map.of("userId", row.userId(), "no", row.no(), "name", row.name(),
                        "departmentId", row.departmentId(), "departmentName", row.departmentName()))
                .toList();
        return page(page, pageSize, directory.departmentUserCount(departmentId, keyword), items);
    }

    private void requireOrganizationRead(Target target) {
        if (!authorization.effectivePermissions(target.user().id(), target.applicationId()).allows("ORG_VIEW")) {
            throw ApiException.forbidden("没有查询统一身份组织目录的权限");
        }
    }

    /** 审计读取同时要求应用 API 能力与单独配置的部门数据范围。 */
    public Map<String, Object> auditLogs(String header, String actor, Long actorId, String keyword,
                                         OffsetDateTime from, OffsetDateTime to, int page, int pageSize) {
        Target target = target(header, COURSE);
        if (target.legacy()) return legacy.auditLogs(header, actor, actorId, keyword, from, to, page, pageSize);
        if (!catalog.decideAuthorityCode(target.user().id(), target.applicationId(), "AV").allowed()) {
            throw ApiException.forbidden("没有查看课程日志的权限");
        }
        List<Long> departments = authorizations.auditDepartments(target.user().id(), target.applicationId());
        if (departments.isEmpty()) throw ApiException.forbidden("未配置课程日志读取范围");
        com.melonhub.rbac.service.port.identity.CourseAuditStore.AuditPage events = courseAudits.courseAuditEvents(COURSE, departments, actor, actorId, keyword,
                from == null ? null : from.toInstant(), to == null ? null : to.toInstant(), page, pageSize);
        Set<Long> actorIds = events.items().stream().map(row -> (Long) row.get("actorId")).filter(Objects::nonNull)
                .collect(java.util.stream.Collectors.toSet());
        Map<Long, List<String>> roles = authorization.assignedRoleCodes(actorIds, target.applicationId());
        List<Map<String, Object>> items = events.items().stream().map(row -> auditItem(row, roles)).toList();
        return page(page, pageSize, events.total(), items);
    }

    private Map<String, Object> auditItem(Map<String, Object> row, Map<Long, List<String>> roles) {
        Long actorId = (Long) row.get("actorId");
        LinkedHashMap<String, Object> actor = new LinkedHashMap<String, Object>();
        actor.put("id", actorId);
        actor.put("name", actorId == null ? row.get("actorNo") : row.get("actorName"));
        actor.put("roles", actorId == null ? List.of() : roles.getOrDefault(actorId, List.of()));
        actor.put("deleted", actorId == null);
        LinkedHashMap<String, Object> item = new LinkedHashMap<String, Object>();
        item.put("id", row.get("id"));
        item.put("at", ((Timestamp) row.get("at")).toInstant().toString());
        item.put("actor", actor);
        item.put("type", row.get("type"));
        item.put("target", row.get("target"));
        addCourseAuditDetails(item, (String) row.get("objectType"), (String) row.get("objectId"), (String) row.get("detail"));
        return item;
    }

    /** 老日志无业务快照时仍返回基本字段。新日志的快照从已封存的详情读取。 */
    private void addCourseAuditDetails(Map<String, Object> item, String objectType, String objectId, String detail) {
        if (objectType == null || objectId == null || detail == null) return;
        String prefix = "objectType=" + objectType + "; objectId=" + objectId + "; before=";
        if (!detail.startsWith(prefix)) return;
        String snapshots = detail.substring(prefix.length());
        try (JsonParser parser = json.createParser(snapshots)) {
            JsonNode before = json.readTree(parser);
            int end = (int) parser.currentLocation().getCharOffset();
            String afterPrefix = "; after=";
            if (!snapshots.startsWith(afterPrefix, end)) return;
            JsonNode after = json.readTree(snapshots.substring(end + afterPrefix.length()));
            if (before != null && before.isObject()) item.put("before", before);
            if (after != null && after.isObject()) item.put("after", after);
            for (String type : List.of("term", "course", "class")) {
                String field = type + "Id";
                String related = type.equals(objectType) ? objectId : relatedAuditObject(field, after, before);
                if (related != null && related.matches("cpm-" + type + "-[0-9]+")) item.put(field, related);
            }
        } catch (IOException invalid) {
            // 历史详情无法解析时保留基本事件，日志查询仍可分页。
        }
    }

    private static String relatedAuditObject(String field, JsonNode after, JsonNode before) {
        if (after != null && after.path(field).isTextual()) return after.path(field).textValue();
        return before != null && before.path(field).isTextual() ? before.path(field).textValue() : null;
    }

    private static Map<String, Object> page(int page, int pageSize, long total, List<?> items) {
        return Map.of("page", page, "pageSize", pageSize, "total", total, "items", items);
    }

    @Transactional
    public Map<String, Object> writeAuditLog(String header, String applicationKey, Requests.IdentityAuditWrite body) {
        Target target = target(header, null);
        if (auth.application(applicationKey).applicationId() != target.applicationId()) {
            throw ApiException.forbidden("调用方与审计日志所属应用不一致");
        }
        String prefix = auditObjectPrefix(target.applicationCode());
        if (!body.objectId().startsWith(prefix + body.objectType() + "-")) {
            throw ApiException.bad("对象标识与对象类型不一致");
        }
        EffectivePermissions effective = authorization.effectivePermissions(target.user().id(), target.applicationId());
        if (!effective.loginAllowed() && (!target.legacy() || identities.roles(target.user().id(), target.applicationCode()).isEmpty())) {
            throw ApiException.forbidden("当前用户不能向目标应用写入审计日志");
        }
        String requestId;
        try {
            requestId = java.util.UUID.fromString(body.requestId()).toString();
        } catch (IllegalArgumentException error) {
            throw ApiException.bad("requestId 必须是 UUID");
        }
        String before = canonical(body.before());
        String after = canonical(body.after());
        Long departmentId = body.departmentId();
        if (departmentId != null && !directory.userBelongsToDepartment(target.user().id(), departmentId)) {
            throw ApiException.forbidden("审计日志部门不属于当前用户");
        }
        if (departmentId == null) departmentId = directory.singleMembershipDepartment(target.user().id()).orElse(null);
        CourseAuditStore.Event event = courseAudits.recordCourseAudit(target.user().id(), target.applicationId(), departmentId, requestId,
                body.type(), body.objectType(), body.objectId(), body.target(), before, after);
        if (event == null) throw ApiException.unauthorized();
        String expectedDetail = "objectType=" + body.objectType() + "; objectId=" + body.objectId()
                + "; before=" + before + "; after=" + after;
        if (!target.user().externalId().equals(event.actor())
                || !body.type().equals(event.identityType())
                || !body.objectType().equals(event.objectType())
                || !body.objectId().equals(event.objectId())
                || !body.target().equals(event.target())
                || (body.departmentId() != null && !body.departmentId().equals(event.departmentId()))
                || !expectedDetail.equals(event.detail())) {
            throw ApiException.conflict("requestId 已用于另一条审计日志");
        }
        LinkedHashMap<String, Object> actor = new LinkedHashMap<String, Object>();
        actor.put("id", target.user().id());
        actor.put("name", target.user().name());
        actor.put("roles", authorization.assignedRoleCodes(target.user().id(), target.applicationId()));
        actor.put("deleted", false);
        LinkedHashMap<String, Object> response = new LinkedHashMap<String, Object>();
        response.put("id", event.id());
        response.put("at", event.createdAt().toString());
        response.put("actor", actor);
        response.put("type", body.type());
        response.put("target", body.target());
        if (body.before() != null) response.put("before", body.before());
        if (body.after() != null) response.put("after", body.after());
        return response;
    }

    private String canonical(Map<String, Object> value) {
        if (value == null) return "null";
        try {
            return json.writeValueAsString(new TreeMap<>(value));
        } catch (JsonProcessingException error) {
            throw ApiException.bad("审计详情不是有效 JSON");
        }
    }

    private static boolean isUiPermission(Target target, com.melonhub.rbac.dto.AuthorizationContracts.Permission permission) {
        return COURSE.equals(target.applicationCode()) ? COURSE_UI_PERMISSIONS.contains(permission.code())
                : permission.kind() != com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind.LOGIN;
    }

    private static String auditObjectPrefix(String applicationCode) {
        return COURSE.equals(applicationCode) ? "cpm-" : applicationCode + "-";
    }

    private static String token(String header) {
        return com.melonhub.rbac.service.port.common.Authorizer.token(header);
    }

    private Session session(String header) {
        String token = token(header);
        Claims claims = tokens.verifyAnyAudience(token);
        UserRow user = sessions.sessionUser(Credentials.hash(token), claims.audience().get(0), Instant.now())
                .filter(value -> value.externalId().equals(claims.subject())).orElseThrow(ApiException::unauthorized);
        return new Session(user, claims.audience());
    }

    private Target target(String header, String application) {
        Session session = session(header);
        if (application == null) {
            if (session.audience().size() != 1) throw ApiException.bad("多受众会话需要指定目标应用");
            application = session.audience().get(0);
        }
        if (!session.audience().contains(application)) throw ApiException.unauthorized();
        long applicationId = authorizations.applicationId(application).orElse(0L);
        boolean legacyCourse = COURSE.equals(application) && isLegacyCourse();
        if (legacyCourse && applicationId != 0 && !authorizations.applicationEnabled(applicationId)) {
            throw ApiException.forbidden("目标应用已停用");
        }
        if (!legacyCourse) requireLogin(session.user().id(), applicationId);
        return new Target(session.user(), application, applicationId, legacyCourse);
    }

    private boolean isLegacyCourse() {
        return !courseGlobalEnabled;
    }

    private void requireLogin(long userId, long applicationId) {
        if (!authorization.effectivePermissions(userId, applicationId).loginAllowed()) {
            throw ApiException.forbidden("未获授权登录目标应用");
        }
    }

    private record Session(IdentitySessionStore.UserRow user, List<String> audience) {}
    private record Target(IdentitySessionStore.UserRow user, String applicationCode, long applicationId, boolean legacy) {}
}
