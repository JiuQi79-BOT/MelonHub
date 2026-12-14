DELETE mapping
FROM global_role_permissions mapping
JOIN global_roles role ON role.id = mapping.role_id
JOIN application_permissions permission ON permission.id = mapping.permission_id
JOIN applications app ON app.id = permission.application_id
WHERE app.code = 'course-project-management'
  AND role.code = 'teacher'
  AND permission.code IN (
      'TC', 'TE', 'TD', 'TCM', 'CV', 'CR', 'CRS', 'CE', 'CD', 'CC', 'CTM', 'TV', 'TEC', 'TEE', 'TED', 'AV', 'UL',
      'MCO', 'MTR', 'MTE', 'MLG', 'MCOR', 'MCOE', 'MCOD', 'MCOT', 'MTRC', 'MTRE', 'MTRD', 'MTRM',
      'MTEC', 'MTEE', 'MTED', 'MTEL'
  );

DELETE mapping
FROM global_role_permissions mapping
JOIN global_roles role ON role.id = mapping.role_id
JOIN application_permissions permission ON permission.id = mapping.permission_id
JOIN applications app ON app.id = permission.application_id
WHERE app.code = 'course-project-management'
  AND role.code = 'student'
  AND permission.code = 'CV';
