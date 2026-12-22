import { test } from 'node:test'
import assert from 'node:assert/strict'
import { CARDINALITY, VALID_RULES, INVALID_RULES, ALERT, rule } from './management-components-fixture.mjs'

const valid = VALID_RULES.filter(([, type]) => type === CARDINALITY)
const invalid = INVALID_RULES.filter(([, type]) => type === CARDINALITY)

test('R35 约束表单显示两类主体的基数并拒绝超出边界的输入', async () => {
  for (const [scope, type, params, expected] of valid) {
    const html = await rule(scope, type, params)
    assert.match(html, expected)
    assert.doesNotMatch(html, ALERT)
  }
  for (const [scope, type, params, expected] of invalid) {
    const html = await rule(scope, type, params)
    assert.match(html, ALERT)
    assert.match(html, expected)
  }
})
