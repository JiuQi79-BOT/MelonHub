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

export { renderRule, rule, contact, logs }
