-- 仅存储统一身份管理员的附加管理部门。保留 V26 主部门，既有范围无需回填。
CREATE TABLE console_scope_extra_departments (
    user_id BIGINT NOT NULL,
    department_id BIGINT NOT NULL,
    PRIMARY KEY (user_id, department_id),
    CONSTRAINT fk_console_extra_scope FOREIGN KEY (user_id) REFERENCES console_operator_scopes(user_id) ON DELETE CASCADE,
    CONSTRAINT fk_console_extra_department FOREIGN KEY (department_id) REFERENCES departments(id)
) ENGINE=InnoDB;
