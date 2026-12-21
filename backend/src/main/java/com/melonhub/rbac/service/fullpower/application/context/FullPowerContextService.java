package com.melonhub.rbac.service.fullpower.application.context;

import com.melonhub.rbac.dto.ContextContracts.CheckResult;
import com.melonhub.rbac.dto.ContextContracts.ContextResult;
import com.melonhub.rbac.dto.ContextContracts.IssueCommand;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.fullpower.domain.model.PermissionContextAggregate;
import com.melonhub.rbac.service.port.context.ContextUseCase;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * DDD 应用服务：业务系统权限上下文签发、生效查询、批量鉴权与撤销。
 * 部门切换保护、激活角色子集规则、最早到期刷新时间与鉴权评估全部委托给 {@link PermissionContextAggregate}。
 */
@Service
@ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "fullpower")
public class FullPowerContextService implements ContextUseCase {
    private final ContextCatalogService catalog;

    public FullPowerContextService(ContextCatalogService catalog) {
        this.catalog = catalog;
    }

    @Override
    @Transactional
    public Map<String, Object> issue(long app, Requests.Context input, String actor) {
        return catalog.issue(app, input, actor);
    }

    @Override
    @Transactional
    public ContextResult issueContext(long app, IssueCommand input, String actor) {
        return catalog.issueContext(app, input, actor);
    }

    @Override
    public Map<String, Object> effective(long app, String token) {
        return catalog.effective(app, token);
    }

    @Override
    public ContextResult effectiveContext(long app, String token) {
        return catalog.effectiveContext(app, token);
    }

    @Override
    public Map<String, Object> check(long app, String token, List<String> requested) {
        return catalog.check(app, token, requested);
    }

    @Override
    public CheckResult checkPermissions(long app, String token, List<String> requested) {
        return catalog.checkPermissions(app, token, requested);
    }

    @Override
    @Transactional
    public void revoke(long app, String token, String actor) {
        catalog.revoke(app, token, actor);
    }

}
