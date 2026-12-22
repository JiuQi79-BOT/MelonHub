import { test } from 'node:test'
import assert from 'node:assert/strict'
import { TOKEN, mountLogin } from './console-login-fixture.mjs'

const BAD_CREDENTIALS = { status: 401, code: 'BAD_CREDENTIALS', message: '账号或密码错误' }

const PROFILE_REJECTED = { status: 403, code: 'FORBIDDEN', message: '需要控制台权限' }

test('R26 登录展示凭据错误及权限错误，预认证令牌从未写入会话', async t => {
  const login = mountLogin(t, [BAD_CREDENTIALS, { accessToken: TOKEN }, PROFILE_REJECTED])
  await login.submit()
  assert.equal(login.one('a-alert').props.message, BAD_CREDENTIALS.message)
  await login.submit()
  assert.equal(login.one('a-alert').props.message, PROFILE_REJECTED.message)
  assert.deepEqual(login.tokens, [])
  assert.deepEqual(login.principals, [])
})
