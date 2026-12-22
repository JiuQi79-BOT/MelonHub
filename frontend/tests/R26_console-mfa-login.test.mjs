import { test } from 'node:test'
import assert from 'node:assert/strict'
import { nextTick } from 'vue'
import { textContent } from './vue-fixture.mjs'
import { LOGIN, TOKEN, PRINCIPAL, CREDENTIALS, mountLogin } from './console-login-fixture.mjs'

const MFA_CODE = '000001'

const MFA_REQUIRED = { status: 401, code: 'MFA_REQUIRED' }
const MFA_INVALID = { status: 401, code: 'MFA_INVALID' }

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
