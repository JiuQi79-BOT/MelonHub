package com.melonhub.rbac.service.fullpower.application.identity;

import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.AdminPrincipal;
import com.melonhub.rbac.service.fullpower.domain.model.IdentityAccountAggregate;
import com.melonhub.rbac.service.fullpower.domain.value.CoursePermissionCatalog;
import com.melonhub.rbac.service.port.identity.IdentityUseCase;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * DDD 应用服务：课程管理系统统一身份认证、权限查询、组织查询与课程业务审计日志。
 * 所有认证/授权业务判定与审计投影均委托给 {@link IdentityAccountAggregate} 和 {@link CoursePermissionCatalog}。
 */
@Service
@ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "fullpower")
public class FullPowerIdentityService implements IdentityUseCase {
    private final IdentityCatalogService catalog;

    public FullPowerIdentityService(IdentityCatalogService catalog) {
        this.catalog = catalog;
    }

    @Override
    @Transactional
    public Map<String, Object> login(String username, String password, List<String> systems) {
        return catalog.login(username, password, systems);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> auditLogs(String authorization, String actor, Long actorId, String target,
                                         OffsetDateTime from, OffsetDateTime to, int page, int pageSize) {
        return catalog.auditLogs(authorization, actor, actorId, target, from, to, page, pageSize);
    }

    @Override
    @Transactional
    public void logout(String authorization) {
        catalog.logout(authorization);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> currentUser(String authorization) {
        return catalog.currentUser(authorization);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> departments(String authorization, String keyword, Long parentId, int page, int pageSize) {
        return catalog.departments(authorization, keyword, parentId, page, pageSize);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> departmentUsers(String authorization, long departmentId, String keyword, int page, int pageSize) {
        return catalog.departmentUsers(authorization, departmentId, keyword, page, pageSize);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> checkPermission(String authorization, String permission) {
        return catalog.checkPermission(authorization, permission);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> checkApiPermission(String authorization, String operationId) {
        return catalog.checkApiPermission(authorization, operationId);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> lookupUser(String authorization, String userId) {
        return catalog.lookupUser(authorization, userId);
    }

    @Override
    @Transactional
    public long provisionUser(Requests.User body, String password, String actor) {
        return catalog.provisionUser(body, password, actor);
    }

    @Override
    @Transactional
    public long createUser(Requests.UserCreate body, AdminPrincipal principal) {
        return catalog.createUser(body, principal);
    }

    @Override
    @Transactional
    public void setUserPassword(long userId, String password, AdminPrincipal principal) {
        catalog.setUserPassword(userId, password, principal);
    }

}
