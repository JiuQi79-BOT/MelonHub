CREATE TABLE console_operator_scopes (
    user_id BIGINT PRIMARY KEY,
    scope_kind VARCHAR(16) NOT NULL,
    department_id BIGINT NULL,
    application_id BIGINT NULL,
    CONSTRAINT fk_console_scope_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_console_scope_department FOREIGN KEY (department_id) REFERENCES departments(id),
    CONSTRAINT fk_console_scope_application FOREIGN KEY (application_id) REFERENCES applications(id),
    CONSTRAINT ck_console_scope_kind CHECK (
        (scope_kind = 'PLATFORM' AND department_id IS NULL AND application_id IS NULL)
        OR (scope_kind = 'DEPARTMENT' AND department_id IS NOT NULL AND application_id IS NULL)
        OR (scope_kind = 'APPLICATION' AND department_id IS NULL AND application_id IS NOT NULL)
    )
) ENGINE=InnoDB;
