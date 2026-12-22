package com.melonhub.rbac.service.ddd.application.authorization;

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

/** DDD 用例入口声明事务和生命周期，并转发业务操作。 */
@Service
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "ddd")
@Transactional(readOnly = true)
public class DddApiCatalogService implements ApiCatalogUseCase {
    private final DddApiCatalogCatalog catalog;

    /** 接收本策略的用例协调对象。 */
    public DddApiCatalogService(DddApiCatalogCatalog catalog) {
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
