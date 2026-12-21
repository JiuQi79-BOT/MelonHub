-- 仅适用于 V41 之前仍保留历史表的副本。V41 及以后请使用全局授权查询。
-- 通过批准的只读 MySQL 连接运行。适用于 V17 及保留旧授权表的迁移版本。
-- 结果含内部记录 ID 和权限配置，只保存在受控位置；不查询姓名、凭据、令牌或密钥。
SET TRANSACTION ISOLATION LEVEL REPEATABLE READ;
START TRANSACTION WITH CONSISTENT SNAPSHOT, READ ONLY;
SET @legacy_preview_at = CURRENT_TIMESTAMP(6);

SELECT @legacy_preview_at AS snapshot_at, MAX(CAST(version AS UNSIGNED)) AS flyway_version
FROM flyway_schema_history
WHERE success AND version REGEXP '^[0-9]+$';

SELECT 'roles' AS item, COUNT(*) AS total FROM roles
UNION ALL SELECT 'role_inheritances', COUNT(*) FROM role_inheritances
UNION ALL SELECT 'role_permissions', COUNT(*) FROM role_permissions
UNION ALL SELECT 'current_grants', COUNT(*) FROM user_roles WHERE expires_at IS NULL OR expires_at > @legacy_preview_at
UNION ALL SELECT 'expired_grants', COUNT(*) FROM user_roles WHERE expires_at <= @legacy_preview_at
UNION ALL SELECT 'access_requests', COUNT(*) FROM access_requests
UNION ALL SELECT 'access_reviews', COUNT(*) FROM access_reviews
UNION ALL SELECT 'review_items', COUNT(*) FROM access_review_items
UNION ALL SELECT 'active_legacy_admins', COUNT(*) FROM admin_accounts WHERE enabled
UNION ALL SELECT 'legacy_admin_sessions', COUNT(*) FROM admin_sessions
UNION ALL SELECT 'legacy_contexts', COUNT(*) FROM permission_contexts
UNION ALL SELECT 'sealed_audit_events', COUNT(*) FROM audit_events WHERE seal_seq IS NOT NULL;

-- 每个来源角色保留独立标识，使用建议编码即可建立旧 ID 到新 ID 的唯一对应。
SELECT r.id AS legacy_role_id, r.department_id, r.application_id, r.code AS legacy_code,
       CONCAT('legacy.role.', r.id) AS proposed_code, r.enabled,
       COUNT(ur.user_id) AS grants,
       SUM(ur.user_id IS NOT NULL AND (ur.expires_at IS NULL OR ur.expires_at > @legacy_preview_at)) AS unexpired_grants
FROM roles r
LEFT JOIN user_roles ur ON ur.role_id = r.id
GROUP BY r.id, r.department_id, r.application_id, r.code, r.enabled
ORDER BY r.application_id, r.department_id, r.id;

SELECT id AS legacy_permission_id, application_id, department_id, code, resource, action
FROM permissions
ORDER BY application_id, department_id, id;

SELECT application_id, department_id, child_role_id, parent_role_id
FROM role_inheritances
ORDER BY application_id, department_id, child_role_id, parent_role_id;

SELECT application_id, department_id, role_id, permission_id
FROM role_permissions
ORDER BY application_id, department_id, role_id, permission_id;

SELECT ur.application_id, ur.department_id, ur.user_id, ur.role_id, ur.grant_id, ur.granted_at, ur.expires_at,
       CASE WHEN ur.expires_at <= @legacy_preview_at THEN 'EXPIRED'
            WHEN NOT u.enabled THEN 'INACTIVE_USER'
            WHEN NOT a.enabled THEN 'INACTIVE_APPLICATION'
            WHEN NOT r.enabled THEN 'INACTIVE_ROLE'
            ELSE 'ELIGIBLE' END AS grant_state
FROM user_roles ur
JOIN users u ON u.id = ur.user_id
JOIN roles r ON r.id = ur.role_id
JOIN applications a ON a.id = ur.application_id
ORDER BY ur.application_id, ur.department_id, ur.user_id, ur.role_id;

-- 展开完整可选的旧授权集合。相同角色允许经停用中间节点继承，只有启用角色本身贡献权限。
-- 现有上下文可以激活其中的子集，因此此表用于比较授权配置和部署前的最大可选权限。
WITH RECURSIVE legacy_effective_roles(user_id, department_id, application_id, role_id) AS (
    SELECT ur.user_id, ur.department_id, ur.application_id, ur.role_id
    FROM user_roles ur
    JOIN users u ON u.id = ur.user_id AND u.enabled
    JOIN roles r ON r.id = ur.role_id AND r.enabled
    JOIN applications a ON a.id = ur.application_id AND a.enabled
    WHERE ur.expires_at IS NULL OR ur.expires_at > @legacy_preview_at
    UNION DISTINCT
    SELECT e.user_id, e.department_id, e.application_id, h.parent_role_id
    FROM legacy_effective_roles e
    JOIN role_inheritances h ON h.child_role_id = e.role_id
        AND h.department_id = e.department_id AND h.application_id = e.application_id
)
SELECT DISTINCT e.application_id, e.department_id, e.user_id, p.id AS permission_id, p.code AS permission_code
FROM legacy_effective_roles e
JOIN roles r ON r.id = e.role_id AND r.enabled
JOIN role_permissions rp ON rp.role_id = e.role_id AND rp.department_id = e.department_id
    AND rp.application_id = e.application_id
JOIN permissions p ON p.id = rp.permission_id
ORDER BY e.application_id, e.department_id, e.user_id, permission_id;

-- 同应用内同码跨部门需逐条确认契约；元数据相同也不能证明业务语义相同。
SELECT application_id, code, COUNT(*) AS source_rows,
       COUNT(DISTINCT BINARY resource, BINARY action) AS metadata_variants
FROM permissions
GROUP BY application_id, code
HAVING COUNT(*) > 1
ORDER BY application_id, code;

-- 旧账号及授权范围供人工盘点。旧管理员不自动转成统一用户。
SELECT id AS legacy_admin_id, parent_id, kind, role, enabled, all_departments, all_applications
FROM admin_accounts
ORDER BY id;

SELECT account_id AS legacy_admin_id, 'DEPARTMENT' AS scope_type, department_id AS scope_id
FROM admin_account_departments
UNION ALL
SELECT account_id, 'APPLICATION', application_id FROM admin_account_applications
ORDER BY legacy_admin_id, scope_type, scope_id;

SELECT role_code, function_code FROM admin_role_functions ORDER BY role_code, function_code;

SELECT a.id AS legacy_admin_id, u.id AS same_name_user_id, a.enabled
FROM admin_accounts a
JOIN users u ON u.external_id = a.username
ORDER BY a.id;

SELECT grant_id, COUNT(*) AS occurrences
FROM user_roles
GROUP BY grant_id
HAVING COUNT(*) > 1;

ROLLBACK;
