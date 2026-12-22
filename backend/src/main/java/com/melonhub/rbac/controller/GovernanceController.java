package com.melonhub.rbac.controller;

import static com.melonhub.rbac.security.AdminFunction.*;

import com.melonhub.rbac.service.port.common.Visibility;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.AdminAccess;
import com.melonhub.rbac.security.AdminPrincipal;
import com.melonhub.rbac.security.RequiresFunction;
import com.melonhub.rbac.service.port.audit.AuditSealUseCase;
import com.melonhub.rbac.service.port.console.ConsoleUseCase;
import com.melonhub.rbac.service.port.governance.GovernanceUseCase;
import com.melonhub.rbac.service.port.rbac.RbacUseCase;
import com.melonhub.rbac.service.port.webhook.WebhookUseCase;
import com.melonhub.rbac.service.port.governance.OrganizationImportUseCase;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

/** Governance console API: approvals, reviews, webhooks, manifests, bulk import, reports and system status. */
@RestController
@RequestMapping("/api/admin")
public class GovernanceController {
    private final GovernanceUseCase g;
    private final ConsoleUseCase console;
    private final WebhookUseCase webhooks;
    private final AuditSealUseCase auditSeal;
    private final RbacUseCase rbac;
    private final OrganizationImportUseCase organizationImport;

    public GovernanceController(GovernanceUseCase g, ConsoleUseCase console, WebhookUseCase webhooks,
                                AuditSealUseCase auditSeal, RbacUseCase rbac, OrganizationImportUseCase organizationImport) {
        this.g = g; this.console = console; this.webhooks = webhooks; this.auditSeal = auditSeal; this.rbac = rbac;
        this.organizationImport = organizationImport;
    }

    @RequiresFunction(DEPARTMENT_MANAGE)
    @PostMapping("/departments/import") Object importDepartments(@Valid @RequestBody Requests.DepartmentImport body, HttpServletRequest req) {
        return organizationImport.importHierarchy(body, AdminAccess.allDepartments(req).actor());
    }

    private static Visibility visible(AdminPrincipal principal) { return principal.visibility(); }
    private static int page(int page) { return Math.max(1, page); }
    private static int size(int size) { return Math.min(200, Math.max(1, size)); }
    private static Map<String,Object> ok() { return Map.of("ok", true); }

    // ---- webhooks ----
    @RequiresFunction(AUTHORIZATION_VIEW)
    @GetMapping("/applications/{id}/webhooks") Object webhooks(@PathVariable long id, HttpServletRequest req) {
        AdminAccess.application(req, id);
        return webhooks.webhooks(id);
    }
    @RequiresFunction(APPLICATION_CREDENTIALS)
    @PostMapping("/applications/{id}/webhooks") Object createWebhook(@PathVariable long id, @Valid @RequestBody Requests.Webhook body,
                                                                     HttpServletRequest req) {
        return webhooks.create(id, body, AdminAccess.application(req, id).actor());
    }
    @RequiresFunction(APPLICATION_CREDENTIALS)
    @PutMapping("/webhooks/{id}") Object updateWebhook(@PathVariable long id, @Valid @RequestBody Requests.Webhook body, HttpServletRequest req) {
        AdminAccess.application(req, appOf(webhooks.webhook(id)));
        webhooks.update(id, body, AdminAccess.of(req).actor());
        return ok();
    }
    @RequiresFunction(APPLICATION_CREDENTIALS)
    @DeleteMapping("/webhooks/{id}") Object deleteWebhook(@PathVariable long id, HttpServletRequest req) {
        AdminAccess.application(req, appOf(webhooks.webhook(id)));
        webhooks.delete(id, AdminAccess.of(req).actor());
        return ok();
    }
    @RequiresFunction(AUTHORIZATION_VIEW)
    @GetMapping("/webhooks/{id}/deliveries") Object deliveries(@PathVariable long id, @RequestParam(defaultValue="1") int page,
                                                               @RequestParam(defaultValue="20") int size, HttpServletRequest req) {
        AdminAccess.application(req, appOf(webhooks.webhook(id)));
        return webhooks.deliveries(id, page(page), size(size));
    }
    @RequiresFunction(APPLICATION_CREDENTIALS)
    @PostMapping("/webhooks/{id}/test") Object testWebhook(@PathVariable long id, HttpServletRequest req) {
        AdminAccess.application(req, appOf(webhooks.webhook(id)));
        webhooks.test(id, AdminAccess.of(req).actor());
        return ok();
    }

    // ---- bulk operations and reports ----
    @RequiresFunction(USER_MANAGE)
    @PostMapping("/users/import") Object importUsers(@Valid @RequestBody Requests.UserImport body, HttpServletRequest req) {
        return g.importUsers(body, AdminAccess.allDepartments(req).actor());
    }
    @RequiresFunction(APPLICATION_MANAGE)
    @PutMapping("/applications/{id}/rate-limit") Object rateLimit(@PathVariable long id, @Valid @RequestBody Requests.RateLimitUpdate body,
                                                                  HttpServletRequest req) {
        rbac.applicationRateLimit(id, body.perSecond(), AdminAccess.application(req, id).actor());
        return ok();
    }

    // ---- search, status and audit chain ----
    @RequiresFunction(ORG_VIEW)
    @GetMapping("/search") Object search(@RequestParam String q, HttpServletRequest req) {
        return console.search(q, visible(AdminAccess.of(req)));
    }
    @RequiresFunction(SYSTEM_VIEW)
    @GetMapping("/system/status") Object status(HttpServletRequest req) {
        return console.status(visible(AdminAccess.of(req)));
    }
    @RequiresFunction(AUDIT_VIEW)
    @GetMapping("/audit/verify") Object verifyAudit(@RequestParam(required=false) Long fromSeq,
                                                    @RequestParam(defaultValue="5000") int limit, HttpServletRequest req) {
        AdminAccess.of(req);
        return auditSeal.verify(fromSeq, Math.min(50_000, Math.max(1, limit)));
    }

    private static long appOf(Map<String,Object> row) { return ((Number) row.get("applicationId")).longValue(); }
}
