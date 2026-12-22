package com.melonhub.rbac.service.ddd.application.constraint;

import com.melonhub.rbac.service.port.constraint.*;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

/** DDD 用例入口声明事务和生命周期，并转发业务操作。 */
@org.springframework.stereotype.Service
@Transactional(readOnly = true)
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "ddd")
public class DddConstraintService implements ConstraintUseCase {
    private final DddConstraintCatalog catalog;

    /** 接收本策略的用例协调对象。 */
    public DddConstraintService(DddConstraintCatalog catalog) {
        this.catalog = catalog;
    }

    @Override
    public List<ConstraintDefinition> list() {
        return catalog.list();
    }

    @Override
    @Transactional
    public ConstraintDefinition save(Long id, ConstraintCommand command, String actor) {
        return catalog.save(id, command, actor);
    }

    @Override
    @Transactional
    public ConstraintDefinition enable(long id, boolean enabled, String actor) {
        return catalog.enable(id, enabled, actor);
    }

    @Override
    @Transactional
    public void delete(long id, String actor) {
        catalog.delete(id, actor);
    }

    @Override
    public ConstraintResult status(Long userId, Long roleId, Long applicationId) {
        return catalog.status(userId, roleId, applicationId);
    }

    @Override
    public void validate(ConstraintScope scope, ConstraintContext context) {
        catalog.validate(scope, context);
    }

    @Override
    public void validateRoleChange(long roleId, Set<Long> parents, Set<Long> permissions) {
        catalog.validateRoleChange(roleId, parents, permissions);
    }
}
