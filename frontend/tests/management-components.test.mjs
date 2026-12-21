import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { createRequire } from 'node:module'
import { parse, compileScript } from '@vue/compiler-sfc'
import { createSSRApp } from 'vue'
import { renderToString } from 'vue/server-renderer'
import ts from 'typescript'

const require = createRequire(import.meta.url)
const src = path => readFileSync(new URL('../src/' + path, import.meta.url), 'utf8')
function moduleFrom(source) {
  const { outputText } = ts.transpileModule(source, {
    compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
  })
  const exports = {}
  const dependency = name => name.startsWith('../') ? moduleFrom(src(name.slice(3) + '.ts')) : require(name)
  new Function('require', 'exports', outputText)(dependency, exports)
  return exports
}

function component(name) {
  const filename = 'components/' + name + '.vue'
  const { descriptor } = parse(src(filename), { filename })
  const code = compileScript(descriptor, { id: name, inlineTemplate: true })
  const sfc = moduleFrom(code.content).default
  return props => renderToString(createSSRApp(sfc, props))
}

const renderRule = component('ConstraintSummary')
const contact = component('UserContact')
const logs = component('RuntimeFilterStatus')
const rule = params => renderRule({ rule: { scope: 'USER_ROLE', type: 'CARDINALITY', params } })

test('约束表单拒绝空值、非整数、负数、反向范围和越界值', async () => {
  for (const params of [{}, { minimum: -1 }, { minimum: 1.5 }, { minimum: 3, maximum: 2 }, { maximum: 2147483648 }])
    assert.match(await rule(params), /role="alert"/)
  assert.match(await rule({minimum: 0, maximum: 2147483647}), /最多 2147483647 个/)
  assert.match(await rule({minimum: 1, maximum: 1}), /至少 1 个/)
})

test('角色互斥与权限共现区分两个方向和不同编号', async () => {
  const pair = (a,b) => renderRule({rule:{scope:'USER_ROLE',type:'MUTUAL_EXCLUSION',params:{leftRoleId:a,rightRoleId:b}}})
  for (const value of [0, 2, '1', Number.MAX_SAFE_INTEGER + 1]) assert.match(await pair(value,2), /role="alert"/)
  assert.match(await pair(1,2), /不能同时持有/)
  assert.match(await renderRule({rule:{scope:'ROLE_PERMISSION',type:'CO_OCCURRENCE',
    params:{requiredPermissionId:2,companionPermissionId:1}}}), /持有 #2 须同时持有 #1/)
})

test('联系方式按文本转义姓名，兼容未登记号码', async () => {
  assert.match(await contact({name:'张<甲>',telephone:''}), /张&lt;甲&gt;.*未登记/s)
  assert.match(await contact({name:'姓名',telephone:'010-00000000'}), /姓名.*010-00000000/s)
})

test('审计检索支持空筛选，拒绝编号、操作人和日期越界，提示离线', async () => {
  const show = (filters, available = true) => logs({ filters:{requestId:'',...filters}, busy:false, available })
  for (const filters of [{}, {requestId:'a'.repeat(128)}, {actorId:1}, {range:['2026-01-01','2026-01-01']}])
    assert.doesNotMatch(await show(filters), /role="alert"/)
  for (const filters of [{requestId:'a'.repeat(129)}, {requestId:'a b'}, {actorId:0}, {range:['2026-02-01','2026-01-01']}])
    assert.match(await show(filters), /role="alert"/)
  assert.match(await show({},false), /独立日志库未启用/)
})
