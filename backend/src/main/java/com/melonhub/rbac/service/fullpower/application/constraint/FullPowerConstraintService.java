package com.melonhub.rbac.service.fullpower.application.constraint;

import com.melonhub.rbac.service.port.constraint.*;
import java.util.Collection;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;

/** 满血模型的同步约束事务边界。 */
@org.springframework.stereotype.Service
@Transactional(readOnly = true)
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "fullpower")
public class FullPowerConstraintService implements ConstraintUseCase {
    private final ConstraintCatalogService catalog;

    public FullPowerConstraintService(ConstraintCatalogService catalog) {
        this.catalog = catalog;
    }

    @Override public List<ConstraintDefinition> list() {
        return catalog.list();
    }

    @Override @Transactional
    public ConstraintDefinition save(Long id, ConstraintCommand command, String actor) {
        return catalog.save(id, command, actor);
    }

    @Override @Transactional
    public ConstraintDefinition enable(long id, boolean enabled, String actor) {
        return catalog.enable(id, enabled, actor);
    }

    @Override @Transactional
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
    public void domainRoles(long user, long department, long application, Collection<Long> add, Collection<Long> remove) {
        catalog.domainRoles(user, department, application, add, remove);
    }

    @Override
    public void review(long application, List<ReviewGrant> revocations) {
        catalog.review(application, revocations);
    }
}
