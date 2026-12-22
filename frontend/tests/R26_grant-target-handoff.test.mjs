import { test } from 'node:test'
import assert from 'node:assert/strict'
import { createPinia } from 'pinia'
import { sourceLoader } from './vue-fixture.mjs'
import { FULL, ORG_OPERATOR } from './console-routing-fixture.mjs'

const GRANT_TARGET = {
  id: 17, name: '示例用户', externalId: 'example-user', enabled: false, telephone: '仅用于断言不传递的测试字段',
}
const GRANT_SUMMARY = { id: GRANT_TARGET.id, name: GRANT_TARGET.name, externalId: GRANT_TARGET.externalId, enabled: GRANT_TARGET.enabled }
const WRONG_TARGET_ID = 18

test('R26 跨页分配只传递所选用户的显示字段，并在读取或会话变化后清空', () => {
  const cleared = []
  const hub = sourceLoader({ './api': { session: { clear: () => cleared.push(true) } } })('store.ts').useHub(createPinia())
  hub.signIn(FULL)
  hub.prepareGrant(GRANT_TARGET)
  assert.deepEqual(hub.takeGrantTarget(GRANT_TARGET.id), GRANT_SUMMARY)
  assert.equal(hub.takeGrantTarget(GRANT_TARGET.id), undefined)
  hub.prepareGrant(GRANT_TARGET)
  assert.equal(hub.takeGrantTarget(WRONG_TARGET_ID), undefined)
  assert.equal(hub.takeGrantTarget(GRANT_TARGET.id), undefined)
  hub.prepareGrant(GRANT_TARGET)
  hub.signIn(ORG_OPERATOR)
  assert.equal(hub.takeGrantTarget(GRANT_TARGET.id), undefined)
  hub.prepareGrant(GRANT_TARGET)
  hub.signOut()
  assert.equal(hub.takeGrantTarget(GRANT_TARGET.id), undefined)
  assert.equal(hub.me, null)
  assert.equal(cleared.length, 1)
})
