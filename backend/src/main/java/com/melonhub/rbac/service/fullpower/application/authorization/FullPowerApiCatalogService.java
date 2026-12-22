package com.melonhub.rbac.service.fullpower.application.authorization;

import com.melonhub.rbac.dto.ApiCatalogContracts.Decision;
import com.melonhub.rbac.dto.ApiCatalogContracts.ImportInput;
import com.melonhub.rbac.dto.ApiCatalogContracts.ImportRow;
import com.melonhub.rbac.dto.ApiCatalogContracts.Operation;
import com.melonhub.rbac.dto.ApiCatalogContracts.OperationInput;
import com.melonhub.rbac.service.port.authorization.ApiCatalogUseCase;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "fullpower")
@Transactional(readOnly = true)
public class FullPowerApiCatalogService implements ApiCatalogUseCase {
    private final ApiCatalogService catalog;

    public FullPowerApiCatalogService(ApiCatalogService catalog) {
        this.catalog = catalog;
    }

    @Override
    public List<Operation> operations(long app) {
        return catalog.operations(app);
    }

    @Override
    @Transactional
    public Operation save(long app, Long id, OperationInput input, String actor) {
        return catalog.save(app, id, input, actor);
    }

    @Override
    @Transactional
    public Operation mapping(long app, long id, Set<Long> permissions, String actor) {
        return catalog.mapping(app, id, permissions, actor);
    }

    @Override
    @Transactional
    public void delete(long app, long id, String actor) {
        catalog.delete(app, id, actor);
    }

    @Override
    public List<ImportRow> preview(long app, ImportInput input) {
        return catalog.preview(app, input);
    }

    @Override
    @Transactional
    public List<ImportRow> apply(long app, ImportInput input, String actor) {
        return catalog.apply(app, input, actor);
    }

    @Override
    public Decision decide(long user, long app, String code) {
        return catalog.decide(user, app, code);
    }

    @Override
    public Decision decideAuthorityCode(long user, long app, String authorityCode) {
        return catalog.decideAuthorityCode(user, app, authorityCode);
    }

    @Override
    public List<String> allowedAuthorityCodes(long user, long app) {
        return catalog.allowedAuthorityCodes(user, app);
    }

}
