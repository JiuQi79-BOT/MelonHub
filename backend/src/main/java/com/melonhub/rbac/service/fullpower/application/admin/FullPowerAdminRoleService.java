package com.melonhub.rbac.service.fullpower.application.admin;

import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.AdminPrincipal;
import com.melonhub.rbac.service.fullpower.domain.model.AdminRoleAggregate;
import com.melonhub.rbac.service.port.admin.AdminRoleUseCase;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * DDD 应用服务：管理员功能清单与自定义管理员角色管理。
 * 所有角色变更不变量由 {@link AdminRoleAggregate} 守护，本层只协调锁、事务与仓储持久化。
 */
@Service
@ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "fullpower")
public class FullPowerAdminRoleService implements AdminRoleUseCase {
    private final AdminRoleCatalogService catalog;

    public FullPowerAdminRoleService(AdminRoleCatalogService catalog) {
        this.catalog = catalog;
    }

    @Override
    public List<Map<String, Object>> functions() {
        return catalog.functions();
    }

    @Override
    public List<Map<String, Object>> roles() {
        return catalog.roles();
    }

    @Override
    @Transactional
    public void create(Requests.AdminRoleCreate input, AdminPrincipal actor) {
        catalog.create(input, actor);
    }

    @Override
    @Transactional
    public void update(String code, Requests.AdminRoleUpdate input, AdminPrincipal actor) {
        catalog.update(code, input, actor);
    }

    @Override
    @Transactional
    public void delete(String code, AdminPrincipal actor) {
        catalog.delete(code, actor);
    }

}
