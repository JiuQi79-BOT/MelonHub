import { test } from 'node:test'
import assert from 'node:assert/strict'
import { CONSTRAINTS, RULE, setup, settle } from './management-workflows-fixture.mjs'

const RULE_PATH = CONSTRAINTS + '/' + RULE.id
const RULE_ENABLED_PATH = RULE_PATH + '/enabled'
const RULE_UPDATED = { scope: RULE.scope, type: RULE.type, enabled: true, params: { minimum: 1, maximum: 2 } }
const RULE_CREATED = { scope: RULE.scope, type: RULE.type, enabled: true, params: { minimum: 0 } }

const INVALID_MINIMUM = -1

test('R35 授权约束页创建、修改、停用及删除规则，非法范围保留原表单', async t => {
  const page = setup(t, 'Constraints', { get: () => [RULE] })
  await settle()
  page.label('a-button', '新建约束').props.onClick()
  await settle()
  const modalTitle = '新建约束'
  const inputs = () => page.all('a-input-number', undefined, page.modal(modalTitle))
  page.update(inputs()[0], INVALID_MINIMUM)
  await settle()
  await page.modal(modalTitle).props.onOk()
  assert.deepEqual(page.calls, [['GET', CONSTRAINTS, undefined]])
  assert.match(page.messages.at(-1)[1], /数量须为非负整数/)
  assert.ok(page.modal(modalTitle))

  page.update(inputs()[0], RULE_CREATED.params.minimum)
  await settle()
  await page.modal(modalTitle).props.onOk()
  assert.deepEqual(page.calls.slice(-2), [['POST', CONSTRAINTS, RULE_CREATED], ['GET', CONSTRAINTS, undefined]])

  page.label('a-button', '编辑').props.onClick()
  await settle()
  const editing = page.modal('编辑约束')
  page.update(page.all('a-input-number', undefined, editing)[0], RULE_UPDATED.params.minimum)
  await settle()
  await editing.props.onOk()
  assert.deepEqual(page.calls.slice(-2), [['PUT', RULE_PATH, RULE_UPDATED], ['GET', CONSTRAINTS, undefined]])

  await page.label('a-button', '停用').props.onClick()
  assert.deepEqual(page.calls.slice(-2), [['PUT', RULE_ENABLED_PATH, { enabled: false }], ['GET', CONSTRAINTS, undefined]])
  await page.one('a-popconfirm').props.onConfirm()
  assert.deepEqual(page.calls.slice(-2), [['DELETE', RULE_PATH, null], ['GET', CONSTRAINTS, undefined]])
})
