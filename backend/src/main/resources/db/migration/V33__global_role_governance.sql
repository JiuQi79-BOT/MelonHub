CREATE TABLE global_role_governance (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    kind VARCHAR(16) NOT NULL,
    status VARCHAR(16) NOT NULL,
    user_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    role_code VARCHAR(100) NOT NULL,
    source_application_id BIGINT NULL,
    reason VARCHAR(500) NOT NULL,
    duration_days INT NULL,
    grant_id VARCHAR(36) NULL,
    expires_at TIMESTAMP(6) NULL,
    opened_by VARCHAR(100) NOT NULL,
    opened_at TIMESTAMP(6) NOT NULL,
    decided_by VARCHAR(100) NULL,
    decided_at TIMESTAMP(6) NULL,
    decision_comment VARCHAR(500) NULL,
    open_slot BOOLEAN NULL,
    UNIQUE (kind, user_id, role_id, open_slot),
    INDEX (status, id)
) ENGINE=InnoDB;

CREATE TABLE global_role_governance_applications (
    case_id BIGINT NOT NULL,
    application_id BIGINT NOT NULL,
    PRIMARY KEY (case_id, application_id),
    CONSTRAINT fk_global_role_governance_app_case FOREIGN KEY (case_id)
        REFERENCES global_role_governance(id) ON DELETE CASCADE
) ENGINE=InnoDB;
