package com.melonhub.rbac.service.fullpower.application.governance;

import com.melonhub.rbac.service.port.common.Visibility;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.fullpower.domain.model.AccessRequestAggregate;
import com.melonhub.rbac.service.fullpower.domain.model.AccessReviewAggregate;
import com.melonhub.rbac.service.port.governance.GovernanceUseCase;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * DDD 应用服务：授权治理（角色申请审批、定期权限复核、分配到期清理、批量导入、清单同步与反查报表）。
 * 核心状态机与校验规则由 {@link AccessRequestAggregate} 与 {@link AccessReviewAggregate} 聚合根守护。
 */
@Service
@ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "fullpower")
public class FullPowerGovernanceService implements GovernanceUseCase {
    private final GovernanceCatalogService catalog;

    public FullPowerGovernanceService(GovernanceCatalogService catalog) {
        this.catalog = catalog;
    }

    @Override
    public Map<String, Object> requests(Long app, Visibility visible, String status, String keyword, int page, int size) {
        return catalog.requests(app, visible, status, keyword, page, size);
    }

    @Override
    public Map<String, Object> request(long id) {
        return catalog.request(id);
    }

    @Override
    @Transactional
    public Map<String, Object> submit(long app, Requests.AccessRequestSubmit body, String actor) {
        return catalog.submit(app, body, actor);
    }

    @Override
    @Transactional
    public Map<String, Object> approve(long id, Requests.RequestApprove body, String actor) {
        return catalog.approve(id, body, actor);
    }

    @Override
    @Transactional
    public Map<String, Object> reject(long id, Requests.RequestReject body, String actor) {
        return catalog.reject(id, body, actor);
    }

    @Override
    @Transactional
    public void cancelOwn(long app, long id, String externalId, String actor) {
        catalog.cancelOwn(app, id, externalId, actor);
    }

    @Override
    public List<Map<String, Object>> myRequests(long app, String externalId) {
        return catalog.myRequests(app, externalId);
    }

    @Override
    public Map<String, Object> myAccess(long app, String externalId, long dept) {
        return catalog.myAccess(app, externalId, dept);
    }

    @Override
    @Transactional
    public Map<String, Object> createReview(Requests.ReviewCreate body, String actor) {
        return catalog.createReview(body, actor);
    }

    @Override
    public Map<String, Object> review(long id) {
        return catalog.review(id);
    }

    @Override
    public List<Map<String, Object>> reviews(Long app, Visibility visible, String status) {
        return catalog.reviews(app, visible, status);
    }

    @Override
    public Map<String, Object> reviewItems(long reviewId, String decision, int page, int size) {
        return catalog.reviewItems(reviewId, decision, page, size);
    }

    @Override
    @Transactional
    public void decideReviewItem(long reviewId, long itemId, Requests.ReviewItemDecision body, String actor) {
        catalog.decideReviewItem(reviewId, itemId, body, actor);
    }

    @Override
    @Transactional
    public Map<String, Object> closeReview(long reviewId, String actor) {
        return catalog.closeReview(reviewId, actor);
    }

    @Override
    @Transactional
    public int expireAssignments(int limit) {
        return catalog.expireAssignments(limit);
    }

    @Override
    @Transactional
    public Map<String, Object> importUsers(Requests.UserImport body, String actor) {
        return catalog.importUsers(body, actor);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> exportManifest(long app, Long departmentFilter, Collection<Long> visibleDepartments) {
        return catalog.exportManifest(app, departmentFilter, visibleDepartments);
    }

    @Override
    @Transactional
    public Map<String, Object> importManifest(long app, Requests.Manifest manifest, String actor, Collection<Long> scope) {
        return catalog.importManifest(app, manifest, actor, scope);
    }

    @Override
    public Map<String, Object> permissionHolders(long app, String code, Long department, Collection<Long> visibleDepartments) {
        return catalog.permissionHolders(app, code, department, visibleDepartments);
    }

    @Override
    public List<Map<String, Object>> expiringAssignments(int days, Visibility visible, Long app) {
        return catalog.expiringAssignments(days, visible, app);
    }

}
