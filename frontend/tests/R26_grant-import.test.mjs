import { test } from 'node:test'
import assert from 'node:assert/strict'
import {
  AUTHORIZATION,
  USER_ID,
  GRANTS,
  CONFLICT_FAILURE,
  GRANT_TARGET,
  ROLE_LIST,
  ASSIGNMENTS,
  setup,
  settle,
} from './management-workflows-fixture.mjs'

const IMPORT = AUTHORIZATION + '/role-grants/import'

const IMPORT_ROW = { externalId: GRANT_TARGET.externalId, roleCode: ROLE_LIST[0].code, expiresAt: ASSIGNMENTS[0].expiresAt }
const IMPORT_VALID = [[IMPORT_ROW], Array.from({ length: 500 }, (_, i) => ({ ...IMPORT_ROW, externalId: 'staff-' + i }))]
const IMPORT_INVALID = [
  '{', JSON.stringify({ grants: [IMPORT_ROW] }), JSON.stringify([]),
  JSON.stringify([null]), JSON.stringify([{ ...IMPORT_ROW, externalId: ' ' }]),
  JSON.stringify([{ ...IMPORT_ROW, roleCode: '' }]), JSON.stringify([{ ...IMPORT_ROW, departmentId: 2 }]),
  JSON.stringify([...IMPORT_VALID[1], IMPORT_ROW]),
]

test('R26 批量分配提交 1 至 500 条，输入无效或服务拒绝时保留导入数据', async t => {
  let fail = false
  const page = setup(t, 'Authorization', {
    query: { tab: 'grants', userId: String(USER_ID) },
    get: () => [],
    send: () => {
      if (fail) throw new Error(CONFLICT_FAILURE)
      return { created: 1, updated: 0, unchanged: 0 }
    },
  })
  await settle()
  const dialog = '按外部标识批量导入全局角色'
  const open = async () => { page.label('a-button', '批量导入').props.onClick(); await settle() }
  const textarea = () => page.one('a-textarea', undefined, page.modal(dialog))
  await open()
  const before = page.calls.length
  for (const input of IMPORT_INVALID) {
    page.update(textarea(), input)
    await page.modal(dialog).props.onOk()
    await settle()
    assert.ok(page.one('a-alert', undefined, page.modal(dialog)).props.message)
  }
  assert.equal(page.calls.length, before)
  fail = true
  const oneRow = JSON.stringify(IMPORT_VALID[0])
  page.update(textarea(), oneRow)
  await page.modal(dialog).props.onOk()
  await settle()
  assert.deepEqual(page.calls.at(-1), ['POST', IMPORT, { grants: IMPORT_VALID[0] }])
  assert.equal(textarea().props.value, oneRow)
  assert.equal(page.one('a-alert', undefined, page.modal(dialog)).props.message, CONFLICT_FAILURE)
  fail = false
  for (const rows of IMPORT_VALID) {
    page.update(textarea(), JSON.stringify(rows))
    await page.modal(dialog).props.onOk()
    await settle()
    assert.deepEqual(page.calls.slice(-2), [['POST', IMPORT, { grants: rows }], ['GET', GRANTS, undefined]])
    await open()
    assert.equal(textarea().props.value, '')
  }
})
