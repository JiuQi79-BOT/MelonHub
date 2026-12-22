export const authorizationPath = '/admin/authorization'
export const isConsoleApplication = (code?: string) => code === 'melonhub-console'
export const recoveryRoleCode = 'platform.superadmin'
export const permissionKinds = { LOGIN: '登录', MENU: '菜单', PAGE: '页面', BUTTON: '按钮' } as const
export type PermissionKind = keyof typeof permissionKinds

export interface ApplicationPermission {
  id: number
  applicationId: number
  parentId: number | null
  code: string
  name: string
  kind: PermissionKind
  route: string | null
  sortOrder: number
  enabled: boolean
}

export interface GlobalRole {
  id: number
  code: string
  name: string
  description: string
  enabled: boolean
  parentIds: number[]
  permissionIds: number[]
}

export interface GlobalRoleGrant {
  roleId: number
  grantId: string
  grantedBy: string
  expiresAt: string | null
}

export function derivedRolePermissions(
  role: Pick<GlobalRole, 'enabled' | 'parentIds' | 'permissionIds'>,
  roles: GlobalRole[],
  permissions: ApplicationPermission[],
  enabledApplications: ReadonlySet<number>,
): ApplicationPermission[] {
  if (!role.enabled) return []
  const byRole = new Map(roles.map(parent => [parent.id, parent]))
  const byId = new Map(permissions.map(permission => [permission.id, permission]))
  const direct = new Set(role.permissionIds)
  const candidates = new Set(direct)
  const visitedRoles = new Set<number>()
  const pending = [...role.parentIds]
  while (pending.length) {
    const parent = byRole.get(pending.pop()!)
    if (!parent?.enabled || visitedRoles.has(parent.id)) continue
    visitedRoles.add(parent.id)
    parent.permissionIds.forEach(id => candidates.add(id))
    pending.push(...parent.parentIds)
  }

  const derived = new Set<ApplicationPermission>()
  for (const id of candidates) {
    const leaf = byId.get(id)
    if (!leaf || !enabledApplications.has(leaf.applicationId)) continue
    const path = new Set<ApplicationPermission>()
    let node: ApplicationPermission | undefined = leaf
    while (node) {
      if (!node.enabled || node.applicationId !== leaf.applicationId || path.has(node)) break
      path.add(node)
      if (node.kind === 'LOGIN') {
        path.forEach(permission => { if (!direct.has(permission.id)) derived.add(permission) })
        break
      }
      node = node.parentId == null ? undefined : byId.get(node.parentId)
    }
  }
  return [...derived]
}

export const governanceStatuses = {
  PENDING: '待审批', APPROVED: '已批准', REJECTED: '已驳回', OPEN: '待复核',
  KEPT: '已保留', REVOKED: '已回收', SKIPPED: '授权已变化，未回收',
} as const
export type GovernanceStatus = keyof typeof governanceStatuses
export type GovernanceDecision = 'APPROVE' | 'REJECT' | 'KEEP' | 'REVOKE'

export interface GlobalGovernanceCase {
  id: number
  kind: 'REQUEST' | 'REVIEW'
  status: GovernanceStatus
  userId: number
  roleCode: string
  applicationIds: number[]
  reason: string
  durationDays: number | null
  decidedBy: string | null
  decisionComment: string | null
}

export interface PermissionTreeNode {
  key: string | number
  title: string
  children: PermissionTreeNode[]
  code?: string
  disableCheckbox?: boolean
}

export function permissionTree(permissions: ApplicationPermission[], builtin = false): PermissionTreeNode[] {
  const ordered = [...permissions].sort((a, b) => a.sortOrder - b.sortOrder || a.id - b.id)
  const nodes = new Map(ordered.map(permission => [permission.id, {
    code: builtin ? permission.code : undefined,
    disableCheckbox: builtin && (!permission.enabled || permission.code.startsWith('console.menu.') || permission.kind === 'PAGE'),
    key: permission.id,
    title: permission.name + ' · ' + permissionKinds[permission.kind] + (permission.enabled ? '' : ' · 已停用'),
    children: [],
  } as PermissionTreeNode]))
  const roots: PermissionTreeNode[] = []
  for (const permission of ordered) {
    const node = nodes.get(permission.id)!
    const parent = permission.parentId == null ? undefined : nodes.get(permission.parentId)
    if (parent) parent.children.push(node)
    else roots.push(node)
  }
  return roots
}
