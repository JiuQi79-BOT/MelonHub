/** Console functions; a console page or button is available when the signed-in role grants its function. */
export type AdminFunctionCode = 'org.view' | 'department.manage' | 'user.manage' | 'application.manage' | 'application.credentials'
  | 'user.delete' | 'user.credentials' | 'user.status'
  | 'authorization.view' | 'authorization.configure' | 'authorization.assign' | 'authorization.import' | 'governance.view' | 'request.approve' | 'review.manage'
  | 'audit.view' | 'system.view' | 'account.manage' | 'role.manage'
export type AdminKind = 'MANAGER' | 'DEPARTMENT'
export interface Principal {
  id: number; username: string; displayName: string; role: string; roleName: string; functions: AdminFunctionCode[]
  /** A root of the administrator tree manages every account; kind DEPARTMENT is a leaf limited to its departments. */
  root: boolean; kind: AdminKind
  /** False when the account may only manage the departments in departmentIds (likewise for applications). */
  allDepartments: boolean; departmentIds: number[]
  allApplications: boolean; applicationIds: number[]; mfaEnabled: boolean
}
export interface AdminFunctionDefinition { code: AdminFunctionCode; name: string; category: string }
export interface AdminRoleDefinition {
  code: string; name: string; description: string; builtin: boolean; functions: AdminFunctionCode[]; accountCount: number; createdAt: string
}
export interface Department { id: number; name: string; code: string; createdAt: string; memberCount: number }
export interface Application {
  id: number; name: string; code: string; description: string; owner: string; enabled: boolean; createdAt: string
  permissionCount: number; activeKeyCount: number; rateLimit: number | null
}
export interface ApiKey {
  id: number; name: string; prefix: string; createdBy: string; createdAt: string; expiresAt: string | null
  lastUsedAt: string | null; revokedAt: string | null; status: 'ACTIVE' | 'EXPIRED' | 'REVOKED'
}
export interface User {
  id: number; name: string; externalId: string; email: string; enabled: boolean;
  securityVersion: number; createdAt: string; departmentIds: number[]
}
export type UserSummary = Pick<User, 'id' | 'name' | 'externalId' | 'enabled'>
export interface AuditEvent {
  id: number; actor: string; action: string; target: string; detail: string; sourceIp: string; createdAt: string
  departmentId: number | null; departmentName: string | null; applicationId: number | null; applicationName: string | null
}
export interface Health { status: string; database: string; cache: string; model?: string; storage?: string }
export interface Account {
  id: number; username: string; displayName: string; role: string; enabled: boolean; failedAttempts: number; locked: boolean
  lockedUntil: string | null; lastLoginAt: string | null; passwordChangedAt: string | null; createdAt: string
  activeSessions: number; allApplications: boolean; applicationIds: number[]; mfaEnabled: boolean
  /** The managing account; null for a root. manageable: whether the signed-in operator may change this account. */
  parentId: number | null; kind: AdminKind; allDepartments: boolean; departmentIds: number[]; manageable: boolean
}
export interface Webhook {
  id: number; name: string; url: string; events: string[]; enabled: boolean
  pending: number; failed: number; lastDeliveredAt: string | null; createdAt: string
}
export interface WebhookDelivery {
  id: number; eventId: string; eventType: string; status: 'PENDING' | 'SENDING' | 'DELIVERED' | 'FAILED'
  attempts: number; lastStatus: number | null; lastError: string | null
  nextAttemptAt: string | null; createdAt: string; deliveredAt: string | null
}
export interface SystemCounts {
  users: number; enabledUsers: number; departments: number; applications: number; enabledApplications: number
  roles: number; permissions: number; assignments: number; activeSessions: number
}
/** Every key is always present; the ones read from the database are null while it is unavailable. */
export interface SystemStatus {
  version: string; uptimeSeconds: number; javaVersion: string; cache: string; rateLimit?: string; database: 'UP' | 'DOWN'; databaseLatencyMs: number
  counts: SystemCounts | null
  pendingRequests: number | null; openReviews: number | null; webhookBacklog: number | null; expiringIn7Days: number | null
  audit: AuditSealState | null
}
export interface AuditSealState {
  lastId: number; lastSeq: number; lastHash: string; sealedCount: number; anchorSeq: number
  unsealed: number; total: number; updatedAt: string | null
}
export interface AuditVerifyResult {
  ok: boolean; problem: 'LINK_BROKEN' | 'MODIFIED' | 'TAIL_MISSING' | null; checked: number
  firstSeq: number | null; lastSeq: number | null; firstId: number | null; lastId: number | null
  brokenAt: number | null; brokenSeq: number | null; complete: boolean; nextSeq: number | null; seal: AuditSealState
}
export interface UserImportFailure { line: number; externalId: string; error: string }
export interface UserImportResult { created: number; updated: number; failed: UserImportFailure[] }
export interface SearchResults {
  users: { id: number; name: string; externalId: string; enabled: boolean }[]
  departments: { id: number; name: string; code: string }[]
  applications: { id: number; name: string; code: string; enabled: boolean }[]
  roles: { id: number; name: string; code: string }[]
}
