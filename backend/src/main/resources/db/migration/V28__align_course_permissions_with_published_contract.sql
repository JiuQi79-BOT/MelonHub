DELETE mapping
FROM application_api_permissions mapping
JOIN application_apis api ON api.id = mapping.api_id
JOIN applications app ON app.id = api.application_id
WHERE app.code = 'course-project-management'
  AND api.code IN (
      'listTerms', 'createTerm', 'updateTerm', 'deleteTerm', 'setCurrentTerm', 'cancelCurrentTerm',
      'getCourse', 'createCourse', 'submitCourseReview', 'reviewCourse', 'resetCourseToApplication',
      'updateCourse', 'deleteCourse', 'copyCourse', 'setCourseLeaders', 'listAdminCourses',
      'listTeachers', 'createTeacher', 'updateTeacher', 'deleteTeacher', 'queryAuditLogs',
      'getIdentityUser', 'setClassTeachers', 'refreshCourseSummary'
  );

DELETE api
FROM application_apis api
JOIN applications app ON app.id = api.application_id
WHERE app.code = 'course-project-management'
  AND api.code IN (
      'listTerms', 'createTerm', 'updateTerm', 'deleteTerm', 'setCurrentTerm', 'cancelCurrentTerm',
      'getCourse', 'createCourse', 'submitCourseReview', 'reviewCourse', 'resetCourseToApplication',
      'updateCourse', 'deleteCourse', 'copyCourse', 'setCourseLeaders', 'listAdminCourses',
      'listTeachers', 'createTeacher', 'updateTeacher', 'deleteTeacher', 'queryAuditLogs',
      'getIdentityUser', 'setClassTeachers', 'refreshCourseSummary'
  );

INSERT INTO global_role_permissions (role_id, permission_id)
SELECT role.id, permission.id
FROM global_roles role
JOIN applications app ON app.code = 'course-project-management'
JOIN application_permissions permission ON permission.application_id = app.id
WHERE role.code = 'teacher'
  AND permission.code IN (
      'TC', 'TE', 'TD', 'TCM', 'CV', 'CR', 'CRS', 'CE', 'CD', 'CC', 'CTM', 'TV', 'TEC', 'TEE', 'TED', 'AV', 'UL',
      'MCO', 'MTR', 'MTE', 'MLG', 'MCOR', 'MCOE', 'MCOD', 'MCOT', 'MTRC', 'MTRE', 'MTRD', 'MTRM',
      'MTEC', 'MTEE', 'MTED', 'MTEL'
  )
  AND NOT EXISTS (
      SELECT 1 FROM global_role_permissions existing
      WHERE existing.role_id = role.id AND existing.permission_id = permission.id
  );

INSERT INTO global_role_permissions (role_id, permission_id)
SELECT role.id, permission.id
FROM global_roles role
JOIN applications app ON app.code = 'course-project-management'
JOIN application_permissions permission ON permission.application_id = app.id
WHERE role.code = 'student'
  AND permission.code IN ('course.login', 'CV')
  AND NOT EXISTS (
      SELECT 1 FROM global_role_permissions existing
      WHERE existing.role_id = role.id AND existing.permission_id = permission.id
  );

