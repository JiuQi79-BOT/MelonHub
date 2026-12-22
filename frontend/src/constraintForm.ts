export type Scope = 'USER_ROLE' | 'ROLE_PERMISSION'
export type RuleType = 'CARDINALITY' | 'MUTUAL_EXCLUSION' | 'CO_OCCURRENCE'
export type Params = Record<string, number | string>
export interface Rule { id: number; scope: Scope; type: RuleType; enabled: boolean; params: Params }
export const titles = { CARDINALITY: '基数', MUTUAL_EXCLUSION: '互斥', CO_OCCURRENCE: '共现' }
export function fields(scope: Scope, type: RuleType) {
  const suffix = scope === 'USER_ROLE' ? 'RoleId' : 'PermissionId'
  if (type === 'CARDINALITY') return ['minimum', 'maximum']
  return (type === 'MUTUAL_EXCLUSION' ? ['left', 'right'] : ['required', 'companion']).map(key => key + suffix)
}
export const validId = (value: unknown) => typeof value === 'number' && Number.isSafeInteger(value) && value > 0
export function validate(rule: Rule): string {
  const [a, b] = fields(rule.scope, rule.type).map(k => rule.params[k])
  if (rule.params.applicationId != null && !validId(rule.params.applicationId)) return '应用 ID 必须是正整数'
  if (rule.type === 'CARDINALITY') {
    if (a == null && b == null) return '至少填写一个边界'
    if ([a, b].some(v => v != null && (!Number.isInteger(v) || Number(v) < 0 || Number(v) > 2147483647))) return '数量须为非负整数且不超过 2147483647'
    if (a != null && b != null && a > b) return '最小值不能大于最大值'
  } else if (!validId(a) || !validId(b) || a === b) return '请填写两个不同的正整数 ID'
  return ''
}
export function summary(rule: Rule) {
  const [a, b] = fields(rule.scope, rule.type).map(k => rule.params[k])
  if (rule.type === 'CARDINALITY') return `至少 ${a ?? 0} 个，${b == null ? '不限上限' : '最多 ' + b + ' 个'}`
  return rule.type === 'MUTUAL_EXCLUSION' ? `#${a} 与 #${b} 不能同时持有` : `持有 #${a} 须同时持有 #${b}`
}
