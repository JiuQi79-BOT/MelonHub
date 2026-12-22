import { test } from 'node:test'
import assert from 'node:assert/strict'
import { nextTick } from 'vue'
import { findAll, mount, sourceLoader, textContent } from './vue-test-helpers.mjs'

const LOGIN = '/auth/console/login'
const CURRENT = '/auth/console/me'
const USERNAME = 'fixture-operator'
const PASSWORD = 'fixture-password'
const TOKEN = 'fixture-console-token'
const MFA_CODE = '000001'
const PRINCIPAL = { id: 1, username: USERNAME, functions: ['audit.view'] }
const BAD_CREDENTIALS = { status: 401, code: 'BAD_CREDENTIALS', message: '账号或密码错误' }
const MFA_REQUIRED = { status: 401, code: 'MFA_REQUIRED' }
const MFA_INVALID = { status: 401, code: 'MFA_INVALID' }
const PROFILE_REJECTED = { status: 403, code: 'FORBIDDEN', message: '需要控制台权限' }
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

test('R26 登录成功仅在当前身份查询成功后保存令牌并进入控制台', async t => {
  const login = mountLogin(t, [{ accessToken: TOKEN }, PRINCIPAL])
  await login.submit()
  assert.deepEqual(login.calls, [
    ['POST', LOGIN, CREDENTIALS],
    ['GET', CURRENT, { headers: { Authorization: 'Bearer ' + TOKEN } }],
  ])
  assert.deepEqual(login.tokens, [TOKEN])
  assert.deepEqual(login.principals, [PRINCIPAL])
  assert.equal(login.one('a-input-password').props.value, '')
})

test('R26 登录展示凭据错误及权限错误，预认证令牌从未写入会话', async t => {
  const login = mountLogin(t, [BAD_CREDENTIALS, { accessToken: TOKEN }, PROFILE_REJECTED])
  await login.submit()
  assert.equal(login.one('a-alert').props.message, BAD_CREDENTIALS.message)
  await login.submit()
  assert.equal(login.one('a-alert').props.message, PROFILE_REJECTED.message)
  assert.deepEqual(login.tokens, [])
  assert.deepEqual(login.principals, [])
})

test('R26 两步验证保留六位口令的前导零，错误后清空且可换账号', async t => {
  const login = mountLogin(t, [MFA_REQUIRED, MFA_INVALID, MFA_REQUIRED, { accessToken: TOKEN }, PRINCIPAL])
  await login.submit()
  const field = () => login.one('a-input', node => node.props.autocomplete === 'one-time-code')
  assert.equal(field().props.maxlength, 6)
  login.update('a-input', 'one-time-code', ' ' + MFA_CODE + ' ')
  await login.submit()
  assert.deepEqual(login.calls.at(-1), ['POST', LOGIN, { ...CREDENTIALS, mfaCode: MFA_CODE }])
  assert.equal(field().props.value, '')
  assert.match(login.one('a-alert').props.message, /口令不正确或已使用/)
  assert.deepEqual(login.tokens, [])
  login.one('a-button', node => textContent(node) === '换一个账号').props.onClick()
  await nextTick()
  await login.submit()
  assert.deepEqual(login.calls.at(-1), ['POST', LOGIN, CREDENTIALS])
  login.update('a-input', 'one-time-code', MFA_CODE)
  await login.submit()
  assert.deepEqual(login.tokens, [TOKEN])
  assert.deepEqual(login.principals, [PRINCIPAL])
})
