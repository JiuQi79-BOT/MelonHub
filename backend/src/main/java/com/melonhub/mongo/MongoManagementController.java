package com.melonhub.mongo;

import static com.melonhub.rbac.security.AdminFunction.*;

import com.melonhub.rbac.dao.MongoCourseAuditStore;
import com.melonhub.rbac.dao.MongoManagementStore;
import com.melonhub.rbac.cache.PermissionCache;
import com.melonhub.rbac.dto.AuthorizationContracts.GlobalRequestInput;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.exception.ApiException;
import com.melonhub.rbac.security.AdminAccess;
import com.melonhub.rbac.security.ApplicationCaller;
import com.melonhub.rbac.security.GlobalRateLimiter;
import com.melonhub.rbac.security.RequiresFunction;
import com.melonhub.rbac.service.port.AuthorizationUseCase;
import com.melonhub.rbac.service.port.WebhookUseCase;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;
import org.bson.Document;
import org.springframework.boot.availability.ApplicationAvailability;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.dao.DataAccessException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/** MongoDB 模式下复用控制台组织、用户、应用与软件凭据的 HTTP 路由。 */
@RestController
public class MongoManagementController {
    private final MongoManagementStore management;
    private final MongoTemplate mongo;
    private final PasswordEncoder passwords;
    private final AuthorizationUseCase authorization;
    private final ApplicationAvailability availability;
    private final MongoCourseAuditStore audit;
    private final WebhookUseCase webhooks;
    private final PermissionCache cache;
    private final GlobalRateLimiter rateLimiter;

    public MongoManagementController(MongoManagementStore management, MongoTemplate mongo, PasswordEncoder passwords,
                                     AuthorizationUseCase authorization, ApplicationAvailability availability, MongoCourseAuditStore audit,
                                     WebhookUseCase webhooks, PermissionCache cache, GlobalRateLimiter rateLimiter) {
        this.management = management;
        this.mongo = mongo;
        this.passwords = passwords;
        this.authorization = authorization;
        this.availability = availability;
        this.audit = audit;
        this.webhooks = webhooks;
        this.cache = cache;
        this.rateLimiter = rateLimiter;
    }

    @GetMapping("/api/health")
    public ResponseEntity<Map<String, Object>> health() {
        String cacheStatus = cache.health();
        try {
            mongo.executeCommand(new Document("ping", 1));
            if (availability.getReadinessState() != ReadinessState.ACCEPTING_TRAFFIC) {
                return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                        .body(Map.of("status", "STARTING", "database", "UP", "storage", "mongodb", "cache", cacheStatus));
            }
            return ResponseEntity.ok(Map.of("status", "UP", "database", "UP", "storage", "mongodb", "cache", cacheStatus));
        } catch (DataAccessException unavailable) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("status", "DOWN", "database", "DOWN", "storage", "mongodb", "cache", cacheStatus));
        }
    }

    @RequiresFunction(ORG_VIEW)
    @GetMapping("/api/admin/departments")
    Object departments(HttpServletRequest request) { return management.departments(AdminAccess.of(request).visibleDepartments()); }

    @RequiresFunction(DEPARTMENT_MANAGE)
    @PostMapping("/api/admin/departments")
    Object createDepartment(@Valid @RequestBody Requests.Department input, HttpServletRequest request) {
        return Map.of("id", management.saveDepartment(null, input, AdminAccess.allDepartments(request).actor()));
    }

    @RequiresFunction(DEPARTMENT_MANAGE)
    @PostMapping("/api/admin/departments/import")
    Object importDepartments(@Valid @RequestBody Requests.DepartmentImport input, HttpServletRequest request) {
        return management.importDepartments(input, AdminAccess.allDepartments(request).actor());
    }

    @RequiresFunction(DEPARTMENT_MANAGE)
    @PutMapping("/api/admin/departments/{id}")
    Object updateDepartment(@PathVariable long id, @Valid @RequestBody Requests.Department input, HttpServletRequest request) {
        return Map.of("id", management.saveDepartment(id, input, AdminAccess.department(request, id).actor()));
    }

    @RequiresFunction(DEPARTMENT_MANAGE)
    @DeleteMapping("/api/admin/departments/{id}")
    Object deleteDepartment(@PathVariable long id, HttpServletRequest request) {
        management.deleteDepartment(id, AdminAccess.department(request, id).actor());
        return ok();
    }

    @RequiresFunction(ORG_VIEW)
    @GetMapping("/api/admin/users")
    Object users(@RequestParam(required = false) String keyword, @RequestParam(required = false) Long departmentId,
                 @RequestParam(required = false) Boolean enabled, @RequestParam(defaultValue = "1") int page,
                 @RequestParam(defaultValue = "20") int size, HttpServletRequest request) {
        var principal = departmentId == null ? AdminAccess.of(request) : AdminAccess.department(request, departmentId);
        return management.users(keyword, departmentId, enabled, principal.visibleDepartments(), Math.max(1, page), Math.max(1, Math.min(200, size)));
    }

    @RequiresFunction(ORG_VIEW)
    @GetMapping("/api/admin/users/export")
    Object exportUsers(@RequestParam(required = false) String keyword, @RequestParam(required = false) Long departmentId,
                       @RequestParam(required = false) Boolean enabled, HttpServletRequest request) {
        var principal = departmentId == null ? AdminAccess.of(request) : AdminAccess.department(request, departmentId);
        return management.users(keyword, departmentId, enabled, principal.visibleDepartments(), 1, Integer.MAX_VALUE);
    }

    @RequiresFunction(USER_MANAGE)
    @PostMapping("/api/admin/users/import")
    Object importUsers(@Valid @RequestBody Requests.UserImport input, HttpServletRequest request) {
        return management.importUsers(input, AdminAccess.allDepartments(request).actor());
    }

    @RequiresFunction(USER_MANAGE)
    @PostMapping("/api/admin/users")
    @Transactional
    public Object createUser(@Valid @RequestBody Requests.UserCreate input, HttpServletRequest request) {
        var principal = AdminAccess.of(request);
        if (input.identityPassword() != null && !principal.canUse(USER_CREDENTIALS)) {
            throw ApiException.forbidden("当前账号没有管理用户登录凭据功能");
        }
        var user = management.saveUser(null, input.profile(), principal.actor(), principal.visibleDepartments());
        if (input.identityPassword() != null) management.setPassword(user, encode(input.identityPassword()), principal.actor(), principal.visibleDepartments());
        return Map.of("id", user);
    }

    @RequiresFunction(USER_MANAGE)
    @PutMapping("/api/admin/users/{id}")
    Object updateUser(@PathVariable long id, @Valid @RequestBody Requests.User input, HttpServletRequest request) {
        var principal = AdminAccess.of(request);
        return Map.of("id", management.saveUser(id, input, principal.actor(), principal.visibleDepartments()));
    }

    @RequiresFunction(USER_CREDENTIALS)
    @PutMapping("/api/admin/users/{id}/identity-password")
    Object setPassword(@PathVariable long id, @Valid @RequestBody Requests.IdentityPassword input, HttpServletRequest request) {
        var principal = AdminAccess.of(request);
        management.setPassword(id, encode(input.password()), principal.actor(), principal.visibleDepartments());
        return ok();
    }

    @RequiresFunction(USER_CREDENTIALS)
    @PostMapping("/api/admin/identity/credentials/batch")
    Object setPasswords(@Valid @RequestBody Requests.IdentityPasswordBatch input, HttpServletRequest request) {
        var principal = AdminAccess.allDepartments(request);
        if (!principal.canUse(USER_MANAGE)) throw ApiException.forbidden("批量设置凭据还需要维护用户功能");
        int updated = management.setIdentityPasswords(input.userIds(), encode(input.password()), principal.actor());
        return Map.of("updated", updated);
    }

    @RequiresFunction(USER_STATUS)
    @PatchMapping("/api/admin/users/{id}/status")
    Object userStatus(@PathVariable long id, @Valid @RequestBody Requests.Enabled input, HttpServletRequest request) {
        var principal = AdminAccess.of(request);
        management.userStatus(id, input.enabled(), principal.actor(), principal.visibleDepartments());
        return ok();
    }

    @RequiresFunction(USER_STATUS)
    @DeleteMapping("/api/admin/users/{id}/contexts")
    Object revokeSessions(@PathVariable long id, HttpServletRequest request) {
        var principal = AdminAccess.of(request);
        return Map.of("revoked", management.revokeSessions(id, principal.actor(), principal.visibleDepartments()));
    }

    @RequiresFunction(USER_DELETE)
    @DeleteMapping("/api/admin/users/{id}")
    Object deleteUser(@PathVariable long id, HttpServletRequest request) {
        var principal = AdminAccess.of(request);
        management.deleteUser(id, principal.actor(), principal.visibleDepartments());
        return ok();
    }

    @RequiresFunction(ORG_VIEW)
    @GetMapping("/api/admin/applications")
    Object applications(HttpServletRequest request) { return management.applications(AdminAccess.of(request).visibleApplications()); }

    @RequiresFunction(APPLICATION_MANAGE)
    @PostMapping("/api/admin/applications")
    Object createApplication(@Valid @RequestBody Requests.Application input, HttpServletRequest request) {
        var principal = AdminAccess.of(request);
        if (!principal.allApplications()) throw ApiException.forbidden("接入软件需要全部软件的管理范围");
        return management.createApplication(input, principal.actor());
    }

    @RequiresFunction(APPLICATION_MANAGE)
    @PutMapping("/api/admin/applications/{id}")
    Object updateApplication(@PathVariable long id, @Valid @RequestBody Requests.Application input, HttpServletRequest request) {
        return Map.of("id", management.saveApplication(id, input, AdminAccess.application(request, id).actor()));
    }

    @RequiresFunction(APPLICATION_MANAGE)
    @PatchMapping("/api/admin/applications/{id}/status")
    Object applicationStatus(@PathVariable long id, @Valid @RequestBody Requests.Enabled input, HttpServletRequest request) {
        management.applicationStatus(id, input.enabled(), AdminAccess.application(request, id).actor());
        return ok();
    }

    @RequiresFunction(APPLICATION_MANAGE)
    @DeleteMapping("/api/admin/applications/{id}")
    Object deleteApplication(@PathVariable long id, HttpServletRequest request) {
        management.deleteApplication(id, AdminAccess.application(request, id).actor());
        return ok();
    }

    @RequiresFunction(DOMAIN_VIEW)
    @GetMapping("/api/admin/applications/{id}/keys")
    Object listKeys(@PathVariable long id, HttpServletRequest request) {
        AdminAccess.application(request, id);
        return management.keys(id);
    }

    @RequiresFunction(APPLICATION_CREDENTIALS)
    @PostMapping("/api/admin/applications/{id}/keys")
    Object createKey(@PathVariable long id, @Valid @RequestBody Requests.ApiKey input, HttpServletRequest request) {
        return management.createKey(id, input, AdminAccess.application(request, id).actor());
    }

    @RequiresFunction(APPLICATION_CREDENTIALS)
    @DeleteMapping("/api/admin/applications/{id}/keys/{key}")
    Object revokeKey(@PathVariable long id, @PathVariable long key, HttpServletRequest request) {
        management.revokeKey(id, key, AdminAccess.application(request, id).actor());
        return ok();
    }

    @RequiresFunction(APPLICATION_CREDENTIALS)
    @PostMapping("/api/admin/applications/{id}/rotate-key")
    Object rotateKey(@PathVariable long id, HttpServletRequest request) {
        return Map.of("apiKey", management.rotateKey(id, AdminAccess.application(request, id).actor()));
    }

    @RequiresFunction(APPLICATION_MANAGE)
    @PutMapping("/api/admin/applications/{id}/rate-limit")
    Object rateLimit(@PathVariable long id, @Valid @RequestBody Requests.RateLimitUpdate input, HttpServletRequest request) {
        management.setRateLimit(id, input.perSecond(), AdminAccess.application(request, id).actor());
        return ok();
    }

    @RequiresFunction(DOMAIN_VIEW)
    @GetMapping("/api/admin/applications/{id}/webhooks")
    Object webhooks(@PathVariable long id, HttpServletRequest request) {
        AdminAccess.application(request, id);
        return webhooks.webhooks(id);
    }

    @RequiresFunction(APPLICATION_CREDENTIALS)
    @PostMapping("/api/admin/applications/{id}/webhooks")
    Object createWebhook(@PathVariable long id, @Valid @RequestBody Requests.Webhook input, HttpServletRequest request) {
        return webhooks.create(id, input, AdminAccess.application(request, id).actor());
    }

    @RequiresFunction(APPLICATION_CREDENTIALS)
    @PutMapping("/api/admin/webhooks/{id}")
    Object updateWebhook(@PathVariable long id, @Valid @RequestBody Requests.Webhook input, HttpServletRequest request) {
        webhooks.update(id, input, AdminAccess.application(request, webhookApplication(id)).actor());
        return ok();
    }

    @RequiresFunction(APPLICATION_CREDENTIALS)
    @DeleteMapping("/api/admin/webhooks/{id}")
    Object deleteWebhook(@PathVariable long id, HttpServletRequest request) {
        webhooks.delete(id, AdminAccess.application(request, webhookApplication(id)).actor());
        return ok();
    }

    @RequiresFunction(DOMAIN_VIEW)
    @GetMapping("/api/admin/webhooks/{id}/deliveries")
    Object deliveries(@PathVariable long id, @RequestParam(defaultValue = "1") int page,
                      @RequestParam(defaultValue = "20") int size, HttpServletRequest request) {
        AdminAccess.application(request, webhookApplication(id));
        return webhooks.deliveries(id, Math.max(1, page), Math.max(1, Math.min(size, 200)));
    }

    @RequiresFunction(APPLICATION_CREDENTIALS)
    @PostMapping("/api/admin/webhooks/{id}/test")
    Object testWebhook(@PathVariable long id, HttpServletRequest request) {
        webhooks.test(id, AdminAccess.application(request, webhookApplication(id)).actor());
        return ok();
    }

    private long webhookApplication(long id) { return ((Number) webhooks.webhook(id).get("applicationId")).longValue(); }

    @RequiresFunction(DOMAIN_VIEW)
    @GetMapping("/api/admin/overview")
    Object overview(@RequestParam long departmentId, @RequestParam long applicationId, HttpServletRequest request) {
        var principal = AdminAccess.domain(request, departmentId, applicationId);
        return management.overview(departmentId, applicationId, principal.visibleDepartments(), principal.visibleApplications());
    }

    @RequiresFunction(SYSTEM_VIEW)
    @GetMapping("/api/admin/system/status")
    Object systemStatus(HttpServletRequest request) {
        var principal = AdminAccess.of(request);
        long start = System.nanoTime();
        mongo.executeCommand(new Document("ping", 1));
        var result = new java.util.LinkedHashMap<>(management.systemStatus(principal.visibleDepartments(), principal.visibleApplications(), (System.nanoTime() - start) / 1_000_000));
        result.put("cache", cache.health());
        result.put("rateLimit", rateLimiter.status());
        return result;
    }

    @RequiresFunction(AUDIT_VIEW)
    @GetMapping("/api/admin/audit")
    Object events(@RequestParam(required = false) Long departmentId, @RequestParam(required = false) Long applicationId,
                  @RequestParam(required = false) String actor, @RequestParam(required = false) String action,
                  @RequestParam(required = false) String keyword,
                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                  @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size,
                  HttpServletRequest request) {
        var principal = AdminAccess.of(request);
        return audit.events(departmentId, applicationId, principal.visibleDepartments(), principal.visibleApplications(),
                actor, action, keyword, from, to, Math.max(1, page), Math.max(1, Math.min(size, 200)));
    }

    @RequiresFunction(AUDIT_VIEW)
    @GetMapping("/api/admin/audit/export")
    Object exportEvents(@RequestParam(required = false) Long departmentId, @RequestParam(required = false) Long applicationId,
                        @RequestParam(required = false) String actor, @RequestParam(required = false) String action,
                        @RequestParam(required = false) String keyword,
                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                        HttpServletRequest request) {
        var principal = AdminAccess.of(request);
        return audit.events(departmentId, applicationId, principal.visibleDepartments(), principal.visibleApplications(),
                actor, action, keyword, from, to, 1, 5000);
    }

    @RequiresFunction(AUDIT_VIEW)
    @GetMapping("/api/admin/audit/verify")
    Object verifyAudit(@RequestParam(required = false) Long fromSeq, @RequestParam(defaultValue = "5000") int limit,
                       HttpServletRequest request) {
        if (!AdminAccess.allDepartments(request).allApplications()) throw ApiException.forbidden("审计链校验需要全部软件的管理范围");
        return audit.verify(fromSeq, Math.max(1, Math.min(limit, 50000)));
    }

    @PostMapping("/api/v1/global-access-requests")
    @ResponseStatus(HttpStatus.CREATED)
    Object requestRole(@Valid @RequestBody GlobalRequestInput input, HttpServletRequest request) {
        long id = authorization.requestGlobalRole(input, ApplicationCaller.of(request));
        return Map.of("id", id, "status", "PENDING");
    }

    private String encode(String password) {
        if (password.isBlank() || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw ApiException.bad("统一身份密码不能为空，且 UTF-8 长度不能超过 72 字节");
        }
        return passwords.encode(password);
    }

    private static Map<String, Object> ok() { return Map.of("ok", true); }
}
