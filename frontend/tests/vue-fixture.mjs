import { readFileSync } from 'node:fs'
import { createRequire } from 'node:module'
import { dirname, extname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { compileScript, parse } from '@vue/compiler-sfc'
import { transformSync } from 'esbuild'
import { createRenderer, h } from 'vue'

const require = createRequire(import.meta.url)
const sourceRoot = fileURLToPath(new URL('../src/', import.meta.url))

export function sourceLoader(overrides = {}) {
  const modules = new Map()
  const load = path => {
    if (modules.has(path)) return modules.get(path)
    const filename = resolve(sourceRoot, path)
    const source = readFileSync(filename, 'utf8')
    let contents = source
    if (extname(filename) === '.vue') {
      const { descriptor } = parse(source, { filename })
      contents = compileScript(descriptor, { id: path, inlineTemplate: true }).content
    }
    const { code } = transformSync(contents, {
      loader: 'ts',
      format: 'cjs',
      target: ['node18'],
      supported: { 'dynamic-import': false },
      define: { 'import.meta.env': 'undefined' },
    })
    const dependency = name => {
      if (Object.hasOwn(overrides, name)) return overrides[name]
      if (!name.startsWith('.')) return require(name)
      const file = resolve(dirname(filename), extname(name) ? name : name + '.ts')
      return load(file)
    }
    const mod = { exports: {} }
    modules.set(path, mod.exports)
    new Function('require', 'module', 'exports', code)(dependency, mod, mod.exports)
    modules.set(path, mod.exports)
    return mod.exports
  }
  return path => load(resolve(sourceRoot, path))
}

function node(type, text = '') {
  return { type, text, props: {}, style: {}, children: [], parent: null }
}

function remove(child) {
  if (!child.parent) return
  const siblings = child.parent.children
  siblings.splice(siblings.indexOf(child), 1)
  child.parent = null
}

const renderer = createRenderer({
  createElement: type => node(type),
  createText: text => node('#text', text),
  createComment: text => node('#comment', text),
  setText: (child, text) => { child.text = text },
  setElementText: (element, text) => { element.children = []; element.text = text },
  patchProp: (child, key, _previous, value) => { child.props[key] = value },
  parentNode: child => child.parent,
  nextSibling: child => child.parent?.children[child.parent.children.indexOf(child) + 1],
  remove,
  insert(child, parent, anchor) {
    remove(child)
    child.parent = parent
    const index = anchor == null ? parent.children.length : parent.children.indexOf(anchor)
    parent.children.splice(index, 0, child)
  },
})

export function mount(component, props, adapters = {}, setup = () => {}) {
  const root = node('#root')
  const app = renderer.createApp(component, props)
  for (const [name, renderSlots] of Object.entries(adapters)) {
    app.component(name, {
      setup: (_props, { attrs, slots }) => () => h(name, attrs, renderSlots(slots, attrs)),
    })
  }
  setup(app)
  app.mount(root)
  return { root, unmount: () => app.unmount() }
}

export function findAll(root, predicate) {
  return [
    ...(predicate(root) ? [root] : []),
    ...root.children.flatMap(child => findAll(child, predicate)),
  ]
}

export function textContent(node) {
  return (node.type === '#comment' ? '' : node.text || '') + node.children.map(textContent).join('')
}
