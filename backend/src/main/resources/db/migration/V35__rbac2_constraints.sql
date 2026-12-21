-- RBAC2 constraints are data driven. New constraint types use the JSON params column.
CREATE TABLE rbac_constraints (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    scope VARCHAR(32) NOT NULL,
    type VARCHAR(64) NOT NULL,
    params JSON NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT chk_rbac_constraint_scope CHECK (scope IN ('USER_ROLE', 'ROLE_PERMISSION')),
    CONSTRAINT chk_rbac_constraint_type CHECK (type <> ''),
    INDEX idx_rbac_constraints_scope_enabled (scope, enabled)
) ENGINE=InnoDB;
