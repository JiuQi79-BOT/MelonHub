INSERT INTO global_roles (code, name, description, enabled)
SELECT 'platform.superadmin', '平台超级管理员', 'MelonHub 统一身份平台管理角色', TRUE
WHERE NOT EXISTS (SELECT 1 FROM global_roles WHERE code = 'platform.superadmin');

INSERT INTO global_role_permissions (role_id, permission_id)
SELECT role.id, permission.id
FROM global_roles role
JOIN applications app ON app.code = 'melonhub-console'
JOIN application_permissions permission ON permission.application_id = app.id
WHERE role.code = 'platform.superadmin'
  AND permission.code IN (
      'console.login', 'console.authorization', 'domain.view', 'domain.configure', 'domain.assign', 'role.manage',
      'org.view', 'department.manage', 'user.manage', 'user.status', 'user.delete', 'user.credentials',
      'application.manage', 'application.credentials', 'domain.transfer', 'governance.view', 'request.approve',
      'review.manage', 'audit.view', 'system.view', 'account.manage'
  )
  AND NOT EXISTS (
      SELECT 1 FROM global_role_permissions existing
      WHERE existing.role_id = role.id AND existing.permission_id = permission.id
  );
