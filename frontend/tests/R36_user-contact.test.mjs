import { test } from 'node:test'
import assert from 'node:assert/strict'
import { contact } from './management-components-fixture.mjs'

test('联系方式按文本转义姓名，兼容未登记号码', async () => {
  assert.match(await contact({name:'张<甲>',telephone:''}), /张&lt;甲&gt;.*未登记/s)
  assert.match(await contact({name:'姓名',telephone:'010-00000000'}), /姓名.*010-00000000/s)
})
