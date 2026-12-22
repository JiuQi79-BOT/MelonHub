import { test } from 'node:test'
import assert from 'node:assert/strict'
import {
  AUTHORIZATION,
  USER_ID,
  GRANTS,
  CONFLICT_FAILURE,
  ROLE_LIST,
  ASSIGNMENTS,
  setup,
  settle,
} from './management-workflows-fixture.mjs'

const ROLES = AUTHORIZATION + '/roles'

const COMPANIONS = [10, 11]

test('R26 组合分配使用已有有效角色作为初值，按整组提交并保留冲突表单', async t => {
  let fail = true
  const page = setup(t, 'Authorization', {
    query: { tab: 'grants', userId: String(USER_ID) },
    get: path => path === ROLES ? ROLE_LIST : path === GRANTS ? ASSIGNMENTS : [],
    send: () => { if (fail) throw new Error(CONFLICT_FAILURE) },
  })
  await settle()
  page.label('a-button', '组合分配').props.onClick()
  await settle()
  const dialog = '组合分配全局角色'
  const select = () => page.one('a-select', undefined, page.modal(dialog))
  assert.deepEqual(select().props.value, [10])
  assert.deepEqual(select().props.options.map(option => option.value), [10, 11, 12])
  page.update(select(), COMPANIONS)
  await page.modal(dialog).props.onOk()
  await settle()
  assert.deepEqual(page.calls.at(-1), ['PUT', GRANTS, { roleIds: COMPANIONS }])
  assert.deepEqual(select().props.value, COMPANIONS)
  assert.equal(page.one('a-alert', undefined, page.modal(dialog)).props.message, CONFLICT_FAILURE)

  fail = false
  page.update(select(), [])
  await page.modal(dialog).props.onOk()
  await settle()
  assert.deepEqual(page.calls.slice(-2), [['PUT', GRANTS, { roleIds: [] }], ['GET', GRANTS, undefined]])
  assert.equal(page.all('a-modal', node => node.props.open && node.props.title === dialog).length, 0)
})
