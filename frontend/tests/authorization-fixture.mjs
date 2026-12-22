import { readFile } from 'node:fs/promises'
import ts from 'typescript'

const source = await readFile(new URL('../src/authorization.ts', import.meta.url), 'utf8')
const { outputText } = ts.transpileModule(source, { compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.ESNext } })
const { derivedRolePermissions } = await import(`data:text/javascript;base64,${Buffer.from(outputText).toString('base64')}`)

const permissions = [
  { id: 1, kind: 'LOGIN', parentId: null, applicationId: 1, enabled: true },
  { id: 2, kind: 'PAGE', parentId: 1, applicationId: 1, enabled: true },
  { id: 3, kind: 'BUTTON', parentId: 2, applicationId: 1, enabled: true },
  { id: 4, kind: 'BUTTON', parentId: 2, applicationId: 1, enabled: true },
  { id: 5, kind: 'LOGIN', parentId: null, applicationId: 2, enabled: true },
  { id: 6, kind: 'BUTTON', parentId: 5, applicationId: 2, enabled: true },
]
const parent = { id: 10, permissionIds: [3, 6], parentIds: [], enabled: true }
const role = { permissionIds: [], parentIds: [10], enabled: true }
const enabledApplications = new Set([1, 2])
const ids = permissions => permissions.map(permission => permission.id).sort()

export { derivedRolePermissions, permissions, parent, role, enabledApplications, ids }
