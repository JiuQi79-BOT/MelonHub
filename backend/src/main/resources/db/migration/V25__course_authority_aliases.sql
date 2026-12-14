ALTER TABLE application_apis ADD COLUMN authority_code VARCHAR(100) COLLATE utf8mb4_bin NULL;

UPDATE application_apis api
JOIN applications app ON app.id = api.application_id AND app.code = 'course-project-management'
SET api.authority_code = CASE api.code
    WHEN 'createTerm' THEN 'TC' WHEN 'updateTerm' THEN 'TE' WHEN 'deleteTerm' THEN 'TD'
    WHEN 'setCurrentTerm' THEN 'TCM' WHEN 'cancelCurrentTerm' THEN 'TCM'
    WHEN 'listAdminCourses' THEN 'CV' WHEN 'reviewCourse' THEN 'CR'
    WHEN 'resetCourseToApplication' THEN 'CRS' WHEN 'updateCourse' THEN 'CE'
    WHEN 'deleteCourse' THEN 'CD' WHEN 'copyCourse' THEN 'CC' WHEN 'setCourseLeaders' THEN 'CTM'
    WHEN 'listTeachers' THEN 'TV' WHEN 'createTeacher' THEN 'TEC' WHEN 'updateTeacher' THEN 'TEE'
    WHEN 'deleteTeacher' THEN 'TED' WHEN 'queryAuditLogs' THEN 'AV' WHEN 'getIdentityUser' THEN 'UL'
    ELSE NULL END;

INSERT INTO application_apis (application_id, code, name, method, route, route_key, enabled, authority_code)
SELECT app.id, seed.code, seed.name, seed.method, seed.route, seed.route_key, TRUE, seed.authority_code
FROM applications app
JOIN (
    SELECT 'setClassTeachers' AS code, '指派任课教师' AS name, 'PUT' AS method,
           '/classes/{classId}/teachers' AS route, '/classes/{}/teachers' AS route_key, 'CTM' AS authority_code
    UNION ALL SELECT 'refreshCourseSummary', '刷新课程汇总', 'PUT',
           '/courses/{courseId}/summary', '/courses/{}/summary', 'CE'
) seed
WHERE app.code = 'course-project-management'
  AND NOT EXISTS (SELECT 1 FROM application_apis api WHERE api.application_id = app.id AND api.code = seed.code);

INSERT INTO application_api_permissions (api_id, permission_id)
SELECT api.id, permission.id
FROM application_apis api
JOIN applications app ON app.id = api.application_id AND app.code = 'course-project-management'
JOIN application_permissions permission ON permission.application_id = app.id AND permission.code = api.authority_code
WHERE api.code IN ('setClassTeachers', 'refreshCourseSummary')
  AND NOT EXISTS (SELECT 1 FROM application_api_permissions m WHERE m.api_id = api.id AND m.permission_id = permission.id);
