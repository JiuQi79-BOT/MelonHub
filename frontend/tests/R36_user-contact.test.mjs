import { test } from 'node:test'
import assert from 'node:assert/strict'
import { render } from './management-components-fixture.mjs'

const CONTACTS = [
  [{ name: '张<甲>', telephone: '' }, /张&lt;甲&gt;.*未登记/s],
  [{ name: '姓名', telephone: '010-00000000' }, /姓名.*010-00000000/s],
  [{ name: '姓&名', telephone: '号码<&>' }, /姓&amp;名.*号码&lt;&amp;&gt;/s],
]

test('R36 联系方式按文本显示姓名及号码，并对空号码显示未登记', async () => {
  for (const [contact, expected] of CONTACTS) {
    const html = await render('UserContact', contact)
    assert.match(html, expected)
    assert.match(html, /姓名.*电话号码/s)
  }
})
