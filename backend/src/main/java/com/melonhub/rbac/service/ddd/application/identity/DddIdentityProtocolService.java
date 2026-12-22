package com.melonhub.rbac.service.ddd.application.identity;

import com.melonhub.rbac.service.port.identity.IdentityProtocolUseCase;
import com.melonhub.rbac.dto.Requests;
import java.time.OffsetDateTime;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** DDD 用例入口声明事务和生命周期，并转发业务操作。 */
@Service
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "ddd")
@Transactional(readOnly = true)
public class DddIdentityProtocolService implements IdentityProtocolUseCase {
    private final DddIdentityProtocolCatalog catalog;

    /** 接收本策略的用例协调对象。 */
    public DddIdentityProtocolService(DddIdentityProtocolCatalog catalog) {
        this.catalog = catalog;
    }

    @Transactional
    public Map<String, Object> login(Requests.IdentityLogin body) {
        return catalog.login(body);
    }

    @Transactional
    public void logout(String header) {
        catalog.logout(header);
    }

    public Map<String, Object> currentUser(String header, String application) {
        return catalog.currentUser(header, application);
    }

    public Map<String, Object> checkUiPermission(String header, String application, String permission) {
        return catalog.checkUiPermission(header, application, permission);
    }

    public Map<String, Object> checkApiPermission(String header, String application, String operationId) {
        return catalog.checkApiPermission(header, application, operationId);
    }

    public Map<String, Object> lookupUser(String header, String application, String userId) {
        return catalog.lookupUser(header, application, userId);
    }

    public Map<String, Object> apiPermissions(String header, String application) {
        return catalog.apiPermissions(header, application);
    }

    public Map<String, Object> departments(String header, String application, String keyword, Long parentId,
                                            int page, int pageSize) {
        return catalog.departments(header, application, keyword, parentId, page, pageSize);
    }

    public Map<String, Object> departmentUsers(String header, String application, long departmentId, String keyword,
                                                int page, int pageSize) {
        return catalog.departmentUsers(header, application, departmentId, keyword, page, pageSize);
    }

    public Map<String, Object> auditLogs(String header, String actor, Long actorId, String keyword,
                                         OffsetDateTime from, OffsetDateTime to, int page, int pageSize) {
        return catalog.auditLogs(header, actor, actorId, keyword, from, to, page, pageSize);
    }

    @Transactional
    public Map<String, Object> writeAuditLog(String header, String applicationKey, Requests.IdentityAuditWrite body) {
        return catalog.writeAuditLog(header, applicationKey, body);
    }
}
