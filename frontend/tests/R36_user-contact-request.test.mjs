import { test } from 'node:test'
import assert from 'node:assert/strict'
import { textContent } from './vue-fixture.mjs'
import {
  USER_ID,
  ADMIN,
  HTTP_FAILURE,
  GRANT_TARGET,
  EMPTY_RESULT,
  setup,
  settle,
} from './management-workflows-fixture.mjs'

const CONTACT = '/admin/users/' + USER_ID + '/contact'

const ORG_MANAGER = { ...ADMIN, role: 'DEPARTMENT_ADMIN', allDepartments: false, departmentIds: [2] }

const CONTACT_RESULT = { name: '用户甲', telephone: '' }

test('R36 用户联系方式以当前数字 ID 请求，按完整部门范围限制并展示请求错误', async t => {
  const list = { ...EMPTY_RESULT, items: [GRANT_TARGET], total: 1 }
  const manager = setup(t, 'Users', { get: () => list, principal: ORG_MANAGER })
  await settle()
  assert.deepEqual(manager.calls.map(call => call[1]), ['/admin/users'])
  const deniedMenu = manager.label('a-menu-item', '查看联系方式')
  assert.equal(deniedMenu.props.disabled, true)
  manager.one('a-menu').props.onClick({ key: 'contact' })
  await settle()
  assert.deepEqual(manager.calls.map(call => call[1]), ['/admin/users'])

  let failed = false
  const page = setup(t, 'Users', { get: path => {
    if (path !== CONTACT) return list
    if (failed) throw new Error(HTTP_FAILURE)
    return CONTACT_RESULT
  } })
  await settle()
  assert.equal(page.label('a-menu-item', '查看联系方式').props.disabled, false)
  const requestContact = () => page.one('a-menu').props.onClick({ key: 'contact' })
  requestContact()
  await settle()
  assert.deepEqual(page.calls.at(-1), ['GET', CONTACT, undefined])
  const details = page.modal('用户联系方式')
  assert.match(textContent(details), /用户甲.*未登记/s)
  details.props.onCancel()
  await settle()
  failed = true
  requestContact()
  await settle()
  assert.deepEqual(page.messages.at(-1), ['error', HTTP_FAILURE])
  assert.equal(page.all('a-modal', node => node.props.open && node.props.title === '用户联系方式').length, 0)
})
