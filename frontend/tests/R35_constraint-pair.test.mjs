import { test } from 'node:test'
import assert from 'node:assert/strict'
import { CARDINALITY, VALID_RULES, INVALID_RULES, ALERT, rule } from './management-components-fixture.mjs'

const validPairs = VALID_RULES.filter(([, type]) => type !== CARDINALITY)
const invalidPairs = INVALID_RULES.filter(([, type]) => type !== CARDINALITY)

test('R35 约束表单区分互斥和单向共现并拒绝非法关系端点', async () => {
  for (const [scope, type, params, expected] of validPairs) {
    const html = await rule(scope, type, params)
    assert.match(html, expected)
    assert.doesNotMatch(html, ALERT)
  }
  for (const [scope, type, params, expected] of invalidPairs) {
    const html = await rule(scope, type, params)
    assert.match(html, ALERT)
    assert.match(html, expected)
  }
})
