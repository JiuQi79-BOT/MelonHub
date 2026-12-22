export interface RuntimeFilters {
  requestId: string
  actorId?: number
  range?: [string, string]
}

export function runtimeError(filters: RuntimeFilters) {
  const id = filters.requestId.trim()
  if (id && !/^[A-Za-z0-9._:-]{1,128}$/.test(id)) return '请求编号格式不正确，最多 128 个字符'
  if (filters.actorId != null && (!Number.isSafeInteger(filters.actorId) || filters.actorId < 1)) return '请输入正整数操作人 ID'
  if (filters.range && filters.range[0] > filters.range[1]) return '开始日期不能晚于结束日期'
  return ''
}
