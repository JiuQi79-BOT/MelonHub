import { test } from 'node:test'
import assert from 'node:assert/strict'
import { rule } from './management-components-fixture.mjs'

test('约束表单拒绝空值、非整数、负数、反向范围和越界值', async () => {
  for (const params of [{}, { minimum: -1 }, { minimum: 1.5 }, { minimum: 3, maximum: 2 }, { maximum: 2147483648 }])
    assert.match(await rule(params), /role="alert"/)
  assert.match(await rule({minimum: 0, maximum: 2147483647}), /最多 2147483647 个/)
  assert.match(await rule({minimum: 1, maximum: 1}), /至少 1 个/)
})
