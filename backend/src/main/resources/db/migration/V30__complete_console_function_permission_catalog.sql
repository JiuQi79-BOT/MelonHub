INSERT INTO application_permissions (application_id, parent_id, code, name, kind, route, sort_order, enabled)
SELECT page.application_id, page.id, functions.code, functions.name, 'BUTTON', NULL, functions.sort_order, TRUE
FROM application_permissions page
CROSS JOIN (
    SELECT 'org.view' AS code, '查看组织与软件' AS name, 10 AS sort_order UNION ALL
    SELECT 'department.manage', '维护部门', 20 UNION ALL
    SELECT 'user.manage', '维护用户', 30 UNION ALL
    SELECT 'user.status', '启停用户', 40 UNION ALL
    SELECT 'user.delete', '删除用户', 50 UNION ALL
    SELECT 'user.credentials', '管理用户凭据', 60 UNION ALL
    SELECT 'application.manage', '维护软件接入', 70 UNION ALL
    SELECT 'application.credentials', '管理软件凭据', 80 UNION ALL
    SELECT 'domain.transfer', '复制授权配置', 90 UNION ALL
    SELECT 'governance.view', '查看授权治理', 100 UNION ALL
    SELECT 'request.approve', '审批授权申请', 110 UNION ALL
    SELECT 'review.manage', '管理权限复核', 120 UNION ALL
    SELECT 'audit.view', '查看审计日志', 130 UNION ALL
    SELECT 'system.view', '查看系统状态', 140 UNION ALL
    SELECT 'account.manage', '管理平台账号', 150
) functions
WHERE page.application_id = (SELECT id FROM applications WHERE code = 'melonhub-console')
  AND page.code = 'console.authorization'
  AND NOT EXISTS (
      SELECT 1 FROM application_permissions existing
      WHERE existing.application_id = page.application_id AND existing.code = functions.code
  );
