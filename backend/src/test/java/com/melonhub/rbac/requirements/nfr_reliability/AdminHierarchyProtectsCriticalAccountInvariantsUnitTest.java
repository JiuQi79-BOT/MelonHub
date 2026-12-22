package com.melonhub.rbac.requirements.nfr_reliability;

import com.melonhub.rbac.service.ddd.domain.model.AdminHierarchy.AdminNode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.melonhub.rbac.service.ddd.domain.model.AdminHierarchy;
import com.melonhub.rbac.service.ddd.domain.value.AdminScope;
import com.melonhub.rbac.service.ddd.domain.value.DomainException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 独立用例。 */
class AdminHierarchyProtectsCriticalAccountInvariantsUnitTest extends DddDomainAndDualStrategyParityUnitFixture {
    @Test
    @DisplayName("DDD-04 管理员层级聚合根拒绝自改角色、删除最后超管与软件管理员错误作用域轴")
    void adminHierarchyProtectsCriticalAccountInvariants() {
        AdminNode root = new AdminHierarchy.AdminNode(1L, "root", null, "MANAGER", "SUPER_ADMIN", true, AdminScope.unrestricted());
        AdminHierarchy tree = new AdminHierarchy(List.of(root), Map.of(
                "SUPER_ADMIN", Set.of("account.manage", "role.manage"),
                "APP_ADMIN", Set.of("authorization.view")));
        assertThatThrownBy(() -> tree.validateDelete(1L, 1L))
                .isInstanceOf(DomainException.class).extracting("kind").isEqualTo(DomainException.Kind.BAD_REQUEST);
        AdminNode badAppAdmin = new AdminHierarchy.AdminNode(0L, "app1", 1L, "MANAGER", "APP_ADMIN", true,
                new AdminScope(false, Set.of(1L), false, Set.of(2L)));
        assertThatThrownBy(() -> tree.validateCreate(1L, badAppAdmin))
                .isInstanceOf(DomainException.class).extracting("kind").isEqualTo(DomainException.Kind.CONFLICT);
    }
}
