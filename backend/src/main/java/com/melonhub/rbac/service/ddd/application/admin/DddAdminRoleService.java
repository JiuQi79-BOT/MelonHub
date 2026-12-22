package com.melonhub.rbac.service.ddd.application.admin;

import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.AdminPrincipal;
import com.melonhub.rbac.service.port.admin.AdminRoleUseCase;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** DDD 用例入口声明事务和生命周期，并转发业务操作。 */
@Service
@ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "ddd")
public class DddAdminRoleService implements AdminRoleUseCase {
    private final DddAdminRoleCatalog catalog;

    /** 接收本策略的用例协调对象。 */
    public DddAdminRoleService(DddAdminRoleCatalog catalog) {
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
