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

export interface PermissionSource {
  direct: boolean
  inheritedFrom: number[]
}

/** Effective nodes only. An ancestor without an explicit grant or a supplying role is inferred. */
export function rolePermissionSources(
  role: Pick<GlobalRole, 'enabled' | 'parentIds' | 'permissionIds'>,
  roles: GlobalRole[],
  permissions: ApplicationPermission[],
  enabledApplications: ReadonlySet<number>,
): Map<number, PermissionSource> {
  const effective = new Map<number, PermissionSource>()
  if (!role.enabled) return effective
  const byRole = new Map(roles.map(parent => [parent.id, parent]))
  const byId = new Map(permissions.map(permission => [permission.id, permission]))
  const direct = new Set(role.permissionIds)
  const inherited = new Map<number, number[]>()
  const visitedRoles = new Set<number>()
  const pending = [...role.parentIds]
  while (pending.length) {
    const parent = byRole.get(pending.pop()!)
    if (!parent?.enabled || visitedRoles.has(parent.id)) continue
    visitedRoles.add(parent.id)
    for (const id of parent.permissionIds) {
      const sources = inherited.get(id) ?? []
      sources.push(parent.id)
      inherited.set(id, sources)
    }
    pending.push(...parent.parentIds)
  }

  for (const id of new Set([...direct, ...inherited.keys()])) {
    const leaf = byId.get(id)
    if (!leaf || !enabledApplications.has(leaf.applicationId)) continue
    const path = new Set<number>()
    let node: ApplicationPermission | undefined = leaf
    while (node?.enabled && node.applicationId === leaf.applicationId && !path.has(node.id)) {
      path.add(node.id)
      if (node.kind === 'LOGIN') {
        for (const key of path) {
          effective.set(key, { direct: direct.has(key), inheritedFrom: inherited.get(key) ?? [] })
        }
        break
      }
      node = node.parentId == null ? undefined : byId.get(node.parentId)
    }
  }
  return effective
}

/** Filtering is a view of the draft. Keep ancestor rows so a matching button still has a path. */
export function filterPermissionTree(nodes: PermissionTreeNode[], query: string, selected: ReadonlySet<number> | null) {
  const text = query.trim().toLowerCase()
  if (!text && !selected) return nodes
  function filter(branch: PermissionTreeNode[]): PermissionTreeNode[] {
    const result: PermissionTreeNode[] = []
    for (const node of branch) {
      const children = filter(node.children)
      const matches = !text || [node.permission.name, node.permission.code].some(value => value.toLowerCase().includes(text))
      if (children.length || (matches && (!selected || selected.has(node.key)))) result.push({ ...node, children })
    }
    return result
  }
  return filter(nodes)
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
  key: number
  permission: ApplicationPermission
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
    permission,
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
