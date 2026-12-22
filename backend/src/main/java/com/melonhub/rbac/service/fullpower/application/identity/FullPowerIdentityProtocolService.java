package com.melonhub.rbac.service.fullpower.application.identity;

import com.melonhub.rbac.dto.Requests;
import java.time.OffsetDateTime;
import java.util.Map;
import com.melonhub.rbac.service.port.identity.IdentityProtocolUseCase;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Implements the public identity contract against the signed-in user's single target application. */
@Service
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "fullpower")
@Transactional(readOnly = true)
public class FullPowerIdentityProtocolService implements IdentityProtocolUseCase {
    private final IdentityProtocolCatalogService catalog;

    public FullPowerIdentityProtocolService(IdentityProtocolCatalogService catalog) {
        this.catalog = catalog;
    }

    @Transactional
    @Override
    public Map<String, Object> login(Requests.IdentityLogin body) {
        return catalog.login(body);
    }

    @Transactional
    @Override
    public void logout(String header) {
        catalog.logout(header);
    }

    @Override
    public Map<String, Object> currentUser(String header, String application) {
        return catalog.currentUser(header, application);
    }

    @Override
    public Map<String, Object> checkUiPermission(String header, String application, String permission) {
        return catalog.checkUiPermission(header, application, permission);
    }

    @Override
    public Map<String, Object> checkApiPermission(String header, String application, String operationId) {
        return catalog.checkApiPermission(header, application, operationId);
    }

    @Override
    public Map<String, Object> lookupUser(String header, String application, String userId) {
        return catalog.lookupUser(header, application, userId);
    }

    @Override
    public Map<String, Object> apiPermissions(String header, String application) {
        return catalog.apiPermissions(header, application);
    }

    @Override
    public Map<String, Object> departments(String header, String application, String keyword, Long parentId,
                                            int page, int pageSize) {
        return catalog.departments(header, application, keyword, parentId, page, pageSize);
    }

    @Override
    public Map<String, Object> departmentUsers(String header, String application, long departmentId, String keyword,
                                                int page, int pageSize) {
        return catalog.departmentUsers(header, application, departmentId, keyword, page, pageSize);
    }

    @Override
    public Map<String, Object> auditLogs(String header, String actor, Long actorId, String keyword,
                                         OffsetDateTime from, OffsetDateTime to, int page, int pageSize) {
        return catalog.auditLogs(header, actor, actorId, keyword, from, to, page, pageSize);
    }

    @Transactional
    @Override
    public Map<String, Object> writeAuditLog(String header, String applicationKey, Requests.IdentityAuditWrite body) {
        return catalog.writeAuditLog(header, applicationKey, body);
    }
}
