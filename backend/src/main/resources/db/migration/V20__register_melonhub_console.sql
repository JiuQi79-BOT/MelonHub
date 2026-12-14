INSERT INTO applications (name, code, description, enabled)
VALUES ('MelonHub', 'melonhub-console', '统一授权管理控制台', TRUE);

INSERT INTO application_permissions (application_id, parent_id, code, name, kind, route, sort_order, enabled)
SELECT id, NULL, 'console.login', '登录控制台', 'LOGIN', NULL, 0, TRUE
FROM applications WHERE code = 'melonhub-console';

INSERT INTO application_permissions (application_id, parent_id, code, name, kind, route, sort_order, enabled)
SELECT application_id, id, 'console.authorization', '统一授权', 'PAGE', '/authorization', 10, TRUE
FROM application_permissions WHERE code = 'console.login'
  AND application_id = (SELECT id FROM applications WHERE code = 'melonhub-console');

INSERT INTO application_permissions (application_id, parent_id, code, name, kind, route, sort_order, enabled)
SELECT page.application_id, page.id, functions.code, functions.name, 'BUTTON', NULL, functions.sort_order, TRUE
FROM application_permissions page
CROSS JOIN (
 SELECT 'domain.view' AS code, '查看权限配置' AS name, 20 AS sort_order UNION ALL
 SELECT 'domain.configure', '维护角色与权限', 30 UNION ALL
 SELECT 'domain.assign', '分配全局角色', 40 UNION ALL
 SELECT 'role.manage', '管理平台授权', 50
) functions
WHERE page.code = 'console.authorization'
  AND page.application_id = (SELECT id FROM applications WHERE code = 'melonhub-console');
