CREATE TABLE application_audit_departments (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    application_id BIGINT NOT NULL,
    department_id BIGINT NOT NULL,
    UNIQUE KEY uk_application_audit_department (user_id, application_id, department_id),
    CONSTRAINT fk_application_audit_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_application_audit_app FOREIGN KEY (application_id) REFERENCES applications(id) ON DELETE CASCADE,
    CONSTRAINT fk_application_audit_department FOREIGN KEY (department_id) REFERENCES departments(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- 组织目录沿用既有功能码。管理员按需授予，不将组织读取隐式添加给课程角色。
INSERT INTO application_permissions (application_id, parent_id, code, name, kind, route, sort_order, enabled)
SELECT app.id, login.id, 'ORG_VIEW', '读取组织目录', 'PAGE', NULL, 270, TRUE
FROM applications app
JOIN application_permissions login ON login.application_id = app.id AND login.code = 'course.login'
WHERE app.code = 'course-project-management'
  AND NOT EXISTS (SELECT 1 FROM application_permissions existing
                  WHERE existing.application_id = app.id AND existing.code = 'ORG_VIEW');
