SET @course_application_id := (SELECT id FROM applications WHERE code = 'course-project-management');

INSERT INTO application_permissions (application_id, parent_id, code, name, kind, route, sort_order, enabled)
SELECT @course_application_id, NULL, 'course.login', '课程系统登录', 'LOGIN', NULL, 0, TRUE
WHERE @course_application_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM application_permissions WHERE application_id = @course_application_id AND code = 'course.login');

INSERT INTO application_permissions (application_id, parent_id, code, name, kind, route, sort_order, enabled)
SELECT @course_application_id, login.id, seed.code, seed.name, 'MENU', seed.route, seed.sort_order, TRUE
FROM application_permissions login
CROSS JOIN (
    SELECT 'MCO' AS code, '课程管理' AS name, '/admin/courses' AS route, 10 AS sort_order UNION ALL
    SELECT 'MTR', '学期管理', '/admin/terms', 20 UNION ALL
    SELECT 'MTE', '教师管理', '/admin/teachers', 30 UNION ALL
    SELECT 'MLG', '审计日志', '/admin/audit-logs', 40
) seed
WHERE login.application_id = @course_application_id AND login.code = 'course.login'
  AND NOT EXISTS (SELECT 1 FROM application_permissions p WHERE p.application_id = @course_application_id AND p.code = seed.code);

INSERT INTO application_permissions (application_id, parent_id, code, name, kind, route, sort_order, enabled)
SELECT @course_application_id, menu.id, seed.code, seed.name, 'BUTTON', NULL, seed.sort_order, TRUE
FROM application_permissions menu
JOIN (
    SELECT 'MCO' AS parent_code, 'MCOR' AS code, '审核课程' AS name, 10 AS sort_order UNION ALL
    SELECT 'MCO', 'MCOE', '编辑课程', 20 UNION ALL
    SELECT 'MCO', 'MCOD', '删除课程', 30 UNION ALL
    SELECT 'MCO', 'MCOT', '管理课程团队', 40 UNION ALL
    SELECT 'MTR', 'MTRC', '新建学期', 10 UNION ALL
    SELECT 'MTR', 'MTRE', '编辑学期', 20 UNION ALL
    SELECT 'MTR', 'MTRD', '删除学期', 30 UNION ALL
    SELECT 'MTR', 'MTRM', '管理当前学期', 40 UNION ALL
    SELECT 'MTE', 'MTEC', '添加教师', 10 UNION ALL
    SELECT 'MTE', 'MTEE', '编辑教师', 20 UNION ALL
    SELECT 'MTE', 'MTED', '删除教师', 30 UNION ALL
    SELECT 'MTE', 'MTEL', '查询统一身份用户', 40
) seed ON menu.application_id = @course_application_id AND menu.code = seed.parent_code
WHERE NOT EXISTS (SELECT 1 FROM application_permissions p WHERE p.application_id = @course_application_id AND p.code = seed.code);

INSERT INTO application_permissions (application_id, parent_id, code, name, kind, route, sort_order, enabled)
SELECT @course_application_id, login.id, seed.code, seed.name, 'PAGE', NULL, seed.sort_order, TRUE
FROM application_permissions login
CROSS JOIN (
    SELECT 'TC' AS code, '新建学期' AS name, 100 AS sort_order UNION ALL
    SELECT 'TE', '修改学期', 110 UNION ALL
    SELECT 'TD', '删除学期', 120 UNION ALL
    SELECT 'TCM', '管理当前学期', 130 UNION ALL
    SELECT 'CV', '查看课程', 140 UNION ALL
    SELECT 'CR', '审核课程', 150 UNION ALL
    SELECT 'CRS', '重置课程状态', 160 UNION ALL
    SELECT 'CE', '修改课程', 170 UNION ALL
    SELECT 'CD', '删除课程', 180 UNION ALL
    SELECT 'CC', '拷贝课程', 190 UNION ALL
    SELECT 'CTM', '管理课程团队', 200 UNION ALL
    SELECT 'TV', '查看教师', 210 UNION ALL
    SELECT 'TEC', '添加教师', 220 UNION ALL
    SELECT 'TEE', '修改教师', 230 UNION ALL
    SELECT 'TED', '删除教师', 240 UNION ALL
    SELECT 'AV', '查看审计日志', 250 UNION ALL
    SELECT 'UL', '查询统一身份用户', 260
) seed
WHERE login.application_id = @course_application_id AND login.code = 'course.login'
  AND NOT EXISTS (SELECT 1 FROM application_permissions p WHERE p.application_id = @course_application_id AND p.code = seed.code);

INSERT INTO global_roles (code, name, description, enabled)
SELECT seed.code, seed.name, seed.description, TRUE
FROM (
    SELECT 'teacher' AS code, '教师' AS name, '课程项目管理系统统一身份教师角色' AS description UNION ALL
    SELECT 'student', '学生', '课程项目管理系统统一身份学生角色' UNION ALL
    SELECT 'course.admin', '课程系统管理员', '课程系统管理菜单、按钮与后端 API 权限'
) seed
WHERE NOT EXISTS (SELECT 1 FROM global_roles role WHERE role.code = seed.code);

INSERT INTO global_role_permissions (role_id, permission_id)
SELECT role.id, permission.id
FROM global_roles role
JOIN application_permissions permission ON permission.application_id = @course_application_id
WHERE role.code IN ('teacher', 'student') AND permission.code = 'course.login'
  AND NOT EXISTS (SELECT 1 FROM global_role_permissions rp WHERE rp.role_id = role.id AND rp.permission_id = permission.id);

INSERT INTO global_role_permissions (role_id, permission_id)
SELECT role.id, permission.id
FROM global_roles role
JOIN application_permissions permission ON permission.application_id = @course_application_id
WHERE role.code = 'course.admin'
  AND NOT EXISTS (SELECT 1 FROM global_role_permissions rp WHERE rp.role_id = role.id AND rp.permission_id = permission.id);

INSERT INTO application_apis (application_id, code, name, method, route, route_key, enabled)
SELECT @course_application_id, api.code, api.name, api.method, api.route, api.route_key, TRUE
FROM (
    SELECT 'listTerms' AS code, '学期列表' AS name, 'GET' AS method, '/terms' AS route, '/terms' AS route_key, 'CV' AS permission_code UNION ALL
    SELECT 'createTerm', '新建学期', 'POST', '/terms', '/terms', 'TC' UNION ALL
    SELECT 'updateTerm', '修改学期', 'PATCH', '/terms/{termId}', '/terms/{}', 'TE' UNION ALL
    SELECT 'deleteTerm', '删除学期', 'DELETE', '/terms/{termId}', '/terms/{}', 'TD' UNION ALL
    SELECT 'setCurrentTerm', '设置当前学期', 'PUT', '/current-term', '/current-term', 'TCM' UNION ALL
    SELECT 'cancelCurrentTerm', '取消当前学期', 'DELETE', '/current-term', '/current-term', 'TCM' UNION ALL
    SELECT 'getCourse', '课程详情', 'GET', '/courses/{courseId}', '/courses/{}', 'CV' UNION ALL
    SELECT 'createCourse', '提交新课程', 'POST', '/terms/{termId}/courses', '/terms/{}/courses', 'CE' UNION ALL
    SELECT 'submitCourseReview', '提交课程审核', 'POST', '/courses/{courseId}/submit-review', '/courses/{}/submit-review', 'CR' UNION ALL
    SELECT 'reviewCourse', '审核课程', 'POST', '/courses/{courseId}/review', '/courses/{}/review', 'CR' UNION ALL
    SELECT 'resetCourseToApplication', '重置课程状态', 'POST', '/courses/{courseId}/reset-to-application', '/courses/{}/reset-to-application', 'CRS' UNION ALL
    SELECT 'updateCourse', '修改课程', 'PATCH', '/courses/{courseId}', '/courses/{}', 'CE' UNION ALL
    SELECT 'deleteCourse', '删除课程', 'DELETE', '/courses/{courseId}', '/courses/{}', 'CD' UNION ALL
    SELECT 'copyCourse', '拷贝课程', 'POST', '/courses/copy', '/courses/copy', 'CC' UNION ALL
    SELECT 'setCourseLeaders', '管理课程组长', 'PUT', '/courses/{courseId}/leaders', '/courses/{}/leaders', 'CTM' UNION ALL
    SELECT 'listAdminCourses', '课程列表', 'GET', '/admin/courses', '/admin/courses', 'CV' UNION ALL
    SELECT 'listTeachers', '教师列表', 'GET', '/teachers', '/teachers', 'TV' UNION ALL
    SELECT 'createTeacher', '添加教师', 'POST', '/teachers', '/teachers', 'TEC' UNION ALL
    SELECT 'updateTeacher', '修改教师', 'PATCH', '/teachers/{teacherId}', '/teachers/{}', 'TEE' UNION ALL
    SELECT 'deleteTeacher', '删除教师', 'DELETE', '/teachers/{teacherId}', '/teachers/{}', 'TED' UNION ALL
    SELECT 'queryAuditLogs', '审计日志', 'GET', '/audit-logs', '/audit-logs', 'AV' UNION ALL
    SELECT 'getIdentityUser', '查询统一身份用户', 'GET', '/auth/users/{userId}', '/auth/users/{}', 'UL'
) api
JOIN application_permissions permission ON permission.application_id = @course_application_id
    AND permission.code = api.permission_code
WHERE @course_application_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM application_apis existing WHERE existing.application_id = @course_application_id AND existing.code = api.code);

INSERT INTO application_api_permissions (api_id, permission_id)
SELECT api.id, permission.id
FROM application_apis api
JOIN application_permissions permission ON permission.application_id = api.application_id
JOIN (
    SELECT 'listTerms' AS api_code, 'CV' AS permission_code UNION ALL
    SELECT 'createTerm', 'TC' UNION ALL SELECT 'updateTerm', 'TE' UNION ALL SELECT 'deleteTerm', 'TD' UNION ALL
    SELECT 'setCurrentTerm', 'TCM' UNION ALL SELECT 'cancelCurrentTerm', 'TCM' UNION ALL
    SELECT 'getCourse', 'CV' UNION ALL SELECT 'createCourse', 'CE' UNION ALL SELECT 'submitCourseReview', 'CR' UNION ALL
    SELECT 'reviewCourse', 'CR' UNION ALL SELECT 'resetCourseToApplication', 'CRS' UNION ALL SELECT 'updateCourse', 'CE' UNION ALL
    SELECT 'deleteCourse', 'CD' UNION ALL SELECT 'copyCourse', 'CC' UNION ALL SELECT 'setCourseLeaders', 'CTM' UNION ALL
    SELECT 'listAdminCourses', 'CV' UNION ALL SELECT 'listTeachers', 'TV' UNION ALL SELECT 'createTeacher', 'TEC' UNION ALL
    SELECT 'updateTeacher', 'TEE' UNION ALL SELECT 'deleteTeacher', 'TED' UNION ALL SELECT 'queryAuditLogs', 'AV' UNION ALL
    SELECT 'getIdentityUser', 'UL'
) mapping ON mapping.api_code = api.code AND mapping.permission_code = permission.code
WHERE api.application_id = @course_application_id
  AND NOT EXISTS (SELECT 1 FROM application_api_permissions existing WHERE existing.api_id = api.id AND existing.permission_id = permission.id);
