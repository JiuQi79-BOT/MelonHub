package com.melonhub.rbac.entity;

import com.melonhub.rbac.service.port.constraint.ConstraintScope;
import com.melonhub.rbac.service.port.constraint.ConstraintType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Map;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** MySQL 中保存的 RBAC2 约束定义，参数使用 JSON 以支持后续类型扩展。 */
@Entity
@jakarta.persistence.EntityListeners(com.melonhub.rbac.security.integrity.SignedRows.class)
@Table(name = "rbac_constraints")
@lombok.AllArgsConstructor
@lombok.Getter
public class RbacConstraint {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ConstraintScope scope;

    @Column(nullable = false)
    private String type;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "json")
    private Map<String, Object> params;

    @Column(nullable = false)
    private boolean enabled;

    public RbacConstraint() {
    }

    public Long id() { return id; }

    public ConstraintScope scope() { return scope; }

    public ConstraintType type() { return new ConstraintType(type); }

    public Map<String, Object> params() { return Map.copyOf(params); }

    public boolean enabled() { return enabled; }

    @Column(length = 128) private String signature;
    public String signature() { return signature; }
    public void signature(String value) { signature = value; }

    public void configure(ConstraintScope scope, ConstraintType type, Map<String, Object> params, boolean enabled) {
        this.scope = scope;
        this.type = type.value();
        this.params = Map.copyOf(params);
        this.enabled = enabled;
    }
}
