import { test } from 'node:test'
import assert from 'node:assert/strict'
import { CONSTRAINTS, RULE, setup, settle } from './management-workflows-fixture.mjs'

const CONFLICTS = [{ constraintId: 3, message: '角色数量不符合规则' }, { constraintId: 8, message: '角色互斥' }]
const STATUS_TARGETS = [['userId', 1], ['roleId', 2], ['applicationId', 3]]
const INVALID_ID = 0

test('R35 授权约束页分别查询用户、角色及应用并展示多条违规编号', async t => {
  const page = setup(t, 'Constraints', {
    get: (url, params) => url === CONSTRAINTS ? [RULE] : {
      rules: [RULE], violations: params.userId ? CONFLICTS : [],
    },
  })
  await settle()
  const inspect = () => page.label('a-button', '查看适用规则').props.onClick()
  const target = page.one('a-select', node => node.props.options?.some(option => option.value === 'userId'))
  const id = page.one('a-input-number', node => node.props.placeholder === '对象 ID')
  page.update(id, INVALID_ID)
  await inspect()
  assert.deepEqual(page.calls, [['GET', CONSTRAINTS, undefined]])
  assert.deepEqual(page.messages.at(-1), ['warning', '请输入正整数 ID'])
  for (const [type, value] of STATUS_TARGETS) {
    page.update(target, type)
    page.update(id, value)
    await inspect()
    await settle()
    assert.deepEqual(page.calls.at(-1), ['GET', CONSTRAINTS + '/status', { [type]: value }])
    const alert = page.one('a-alert')
    if (type === 'userId') {
      assert.equal(alert.props.type, 'warning')
      assert.match(alert.props.message, /#3.*#8/)
    } else {
      assert.equal(alert.props.type, 'success')
    }
  }
})
