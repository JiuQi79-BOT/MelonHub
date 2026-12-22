package com.melonhub.rbac.service.fullpower.domain.model;

import com.melonhub.rbac.service.port.constraint.ConstraintScope;
import com.melonhub.rbac.service.port.constraint.ConstraintType;
import java.util.Map;

/** MySQL 中保存的 RBAC2 约束定义，参数使用 JSON 以支持后续类型扩展。 */

@lombok.AllArgsConstructor
@lombok.Getter
public final class RbacConstraint {

    @lombok.Setter private Long id;

    private ConstraintScope scope;

    private ConstraintType type;

    private Map<String, Object> params;

    private boolean enabled;

    protected RbacConstraint() {
    }

    public Long id() { return id; }

    public ConstraintScope scope() { return scope; }

    public ConstraintType type() { return type; }

    public Map<String, Object> params() { return Map.copyOf(params); }

    public boolean enabled() { return enabled; }
}
