-- 仅适用于 V41 之前仍保留历史表的副本。V41 及以后请使用全局授权查询。
-- 在 V34 或保留新旧授权表的后续版本中，通过批准的只读连接运行。
-- 结果包含内部用户 ID 和权限配置，只保存在受控位置。
SET TRANSACTION ISOLATION LEVEL REPEATABLE READ;
START TRANSACTION WITH CONSISTENT SNAPSHOT, READ ONLY;
SET @authorization_comparison_at = CURRENT_TIMESTAMP(6);

SELECT @authorization_comparison_at AS compared_at, MAX(CAST(version AS UNSIGNED)) AS flyway_version
FROM flyway_schema_history
WHERE success AND version REGEXP '^[0-9]+$';

-- 旧模型按部门展开起始角色，再合并同一用户与应用的权限编码。保留差异对应的旧部门 ID。
-- 新模型只展开启用的继承路径，且每条权限必须经同应用的启用祖先到达登录节点。
WITH RECURSIVE legacy_roles(user_id, department_id, application_id, role_id) AS (
    SELECT ur.user_id, ur.department_id, ur.application_id, ur.role_id
    FROM user_roles ur
    JOIN users u ON u.id = ur.user_id AND u.enabled
    JOIN applications a ON a.id = ur.application_id AND a.enabled
    JOIN roles r ON r.id = ur.role_id AND r.enabled
    WHERE ur.expires_at IS NULL OR ur.expires_at > @authorization_comparison_at
    UNION DISTINCT
    SELECT e.user_id, e.department_id, e.application_id, h.parent_role_id
    FROM legacy_roles e
    JOIN role_inheritances h ON h.child_role_id = e.role_id
        AND h.department_id = e.department_id AND h.application_id = e.application_id
), legacy_permissions AS (
    SELECT DISTINCT e.user_id, e.application_id, e.department_id, p.code
    FROM legacy_roles e
    JOIN roles r ON r.id = e.role_id AND r.enabled
    JOIN role_permissions rp ON rp.role_id = r.id
        AND rp.department_id = e.department_id AND rp.application_id = e.application_id
    JOIN permissions p ON p.id = rp.permission_id
), global_roles_by_user(user_id, role_id) AS (
    SELECT g.user_id, g.role_id
    FROM global_role_grants g
    JOIN users u ON u.id = g.user_id AND u.enabled
    JOIN global_roles r ON r.id = g.role_id AND r.enabled
    WHERE g.expires_at IS NULL OR g.expires_at > @authorization_comparison_at
    UNION DISTINCT
    SELECT e.user_id, h.parent_id
    FROM global_roles_by_user e
    JOIN global_role_inheritances h ON h.role_id = e.role_id
    JOIN global_roles r ON r.id = h.parent_id AND r.enabled
), enabled_permission_nodes(application_id, id) AS (
    SELECT p.application_id, p.id
    FROM application_permissions p
    JOIN applications a ON a.id = p.application_id AND a.enabled
    WHERE p.kind = 'LOGIN' AND p.parent_id IS NULL AND p.enabled
    UNION DISTINCT
    SELECT p.application_id, p.id
    FROM enabled_permission_nodes e
    JOIN application_permissions p ON p.application_id = e.application_id AND p.parent_id = e.id AND p.enabled
), global_permission_nodes(user_id, application_id, id) AS (
    SELECT e.user_id, p.application_id, p.id
    FROM global_roles_by_user e
    JOIN global_role_permissions rp ON rp.role_id = e.role_id
    JOIN enabled_permission_nodes p ON p.id = rp.permission_id
    UNION DISTINCT
    SELECT e.user_id, e.application_id, p.parent_id
    FROM global_permission_nodes e
    JOIN application_permissions p ON p.id = e.id AND p.application_id = e.application_id
    WHERE p.parent_id IS NOT NULL
), global_permissions AS (
    SELECT DISTINCT e.user_id, e.application_id, p.code, p.kind
    FROM global_permission_nodes e
    JOIN application_permissions p ON p.id = e.id AND p.application_id = e.application_id
)
SELECT 'LEGACY_ONLY' AS difference, l.application_id, l.user_id, l.code AS permission_code,
       l.department_id AS legacy_department_id, NULL AS global_permission_kind
FROM legacy_permissions l
LEFT JOIN global_permissions g ON g.user_id = l.user_id AND g.application_id = l.application_id AND g.code = l.code
WHERE g.user_id IS NULL
UNION ALL
SELECT 'GLOBAL_ONLY', g.application_id, g.user_id, g.code, NULL, g.kind
FROM global_permissions g
WHERE NOT EXISTS (
    SELECT 1 FROM legacy_permissions l
    WHERE l.user_id = g.user_id AND l.application_id = g.application_id AND l.code = g.code
)
ORDER BY application_id, user_id, permission_code, difference, legacy_department_id;

ROLLBACK;
