const FULL = {
  role: 'SUPER_ADMIN',
  allDepartments: true,
  allApplications: true,
  departmentIds: [],
  applicationIds: [],
  functions: ['authorization.view', 'governance.view', 'org.view', 'audit.view', 'system.view', 'role.manage', 'user.status', 'user.credentials'],
}
const APP_OPERATOR = {
  role: 'APP_ADMIN', allDepartments: true, allApplications: false, departmentIds: [], applicationIds: [7],
  functions: ['authorization.view', 'org.view', 'user.status', 'user.credentials'],
}
const ORG_OPERATOR = {
  role: 'DEPARTMENT_ADMIN', allDepartments: false, allApplications: true, departmentIds: [2], applicationIds: [],
  functions: ['authorization.view', 'org.view', 'role.manage', 'user.status'],
}
const AUDITOR = { ...FULL, role: 'AUDITOR', functions: ['audit.view'] }

export {
  FULL,
  APP_OPERATOR,
  ORG_OPERATOR,
  AUDITOR,
}
