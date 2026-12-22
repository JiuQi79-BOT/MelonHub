import { test } from 'node:test'
import assert from 'node:assert/strict'
import { LOGIN, TOKEN, PRINCIPAL, CREDENTIALS, mountLogin } from './console-login-fixture.mjs'

const CURRENT = '/auth/console/me'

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
