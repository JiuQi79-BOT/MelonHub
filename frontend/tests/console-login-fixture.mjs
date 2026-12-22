import assert from 'node:assert/strict'
import { nextTick } from 'vue'
import { findAll, mount, sourceLoader } from './vue-fixture.mjs'

const LOGIN = '/auth/console/login'

const USERNAME = 'fixture-operator'
const PASSWORD = 'fixture-password'
const TOKEN = 'fixture-console-token'

const PRINCIPAL = { id: 1, username: USERNAME, functions: ['audit.view'] }

const CREDENTIALS = { username: USERNAME, password: PASSWORD }
const ADAPTERS = ['a-alert', 'a-form', 'a-form-item', 'a-input', 'a-input-password', 'a-button']

function mountLogin(t, outcomes) {
  const calls = []
  const tokens = []
  const principals = []
  class ApiError extends Error {
    constructor(response) {
      super(response.message)
      this.code = response.code
      this.status = response.status
    }
  }
  function response() {
    assert.ok(outcomes.length, '未配置下一个请求的响应')
    const outcome = outcomes.shift()
    if (outcome.status) throw new ApiError(outcome)
    return outcome
  }
  const load = sourceLoader({
    '../api': {
      ApiError,
      errorText: error => error.message,
      send: async (method, path, body) => { calls.push([method, path, { ...body }]); return response() },
      api: async (path, options) => { calls.push(['GET', path, options]); return response() },
      session: { save: token => tokens.push(token) },
    },
    '../store': { useHub: () => ({ health: { database: 'UP', cache: 'UP' } }) },
    './ThemeToggle.vue': { render: () => null },
  })
  const adapters = Object.fromEntries(ADAPTERS.map(name => [name, slots => slots.default?.()]))
  const { root, unmount } = mount(load('components/LoginView.vue').default,
    { onSignedIn: principal => principals.push(principal) }, adapters)
  t.after(unmount)
  const one = (type, predicate = () => true) => {
    const node = findAll(root, item => item.type === type && predicate(item))[0]
    assert.ok(node, '找不到登录控件 ' + type)
    return node
  }
  const update = (type, field, value) => one(type, node => node.props.autocomplete === field).props['onUpdate:value'](value)
  update('a-input', 'username', ' ' + USERNAME + ' ')
  update('a-input-password', 'current-password', PASSWORD)
  return { calls, tokens, principals, one, update, submit: async () => { await one('a-form').props.onFinish(); await nextTick() } }
}

export {
  LOGIN,
  TOKEN,
  PRINCIPAL,
  CREDENTIALS,
  mountLogin,
}
