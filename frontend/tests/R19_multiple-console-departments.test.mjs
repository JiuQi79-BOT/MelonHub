import { test } from 'node:test'
import assert from 'node:assert/strict'
import { ADMIN, AUTHORIZATION, USER_ID, setup, settle } from './management-workflows-fixture.mjs'

const SCOPE = `${AUTHORIZATION}/console-operators/${USER_ID}/scope`
const LEGACY_DEPARTMENT = 7
const SAVED_DEPARTMENTS = [7, 8]
const EDITED_DEPARTMENTS = [7, 9]
const OPERATOR = { ...ADMIN, functions: [...ADMIN.functions, 'role.manage'] }

test('R19 管理范围表单回显并完整提交多个部门，兼容旧单部门响应', async t => {
  const page = setup(t, 'Authorization', {
    principal: OPERATOR,
    query: { tab: 'grants', userId: String(USER_ID) },
    get: path => path === SCOPE ? { kind: 'DEPARTMENT', departmentIds: SAVED_DEPARTMENTS } : [],
  })
  await settle()
  const departmentSelect = () => page.one('a-select', element => element.props.placeholder === '选择部门')
  assert.equal(departmentSelect().props.mode, 'multiple')
  assert.deepEqual(departmentSelect().props.value, SAVED_DEPARTMENTS)
  page.update(departmentSelect(), EDITED_DEPARTMENTS)
  await page.label('a-button', '保存管理范围').props.onClick()
  assert.deepEqual(page.calls.at(-1), ['PUT', SCOPE, { kind: 'DEPARTMENT', departmentIds: EDITED_DEPARTMENTS }])

  const legacy = setup(t, 'Authorization', {
    principal: OPERATOR,
    query: { tab: 'grants', userId: String(USER_ID) },
    get: path => path === SCOPE ? { kind: 'DEPARTMENT', targetId: LEGACY_DEPARTMENT } : [],
  })
  await settle()
  assert.deepEqual(legacy.one('a-select', element => element.props.placeholder === '选择部门').props.value, [LEGACY_DEPARTMENT])
})
