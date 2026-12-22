import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { role } from './authorization-fixture.mjs'

test('全局授权页只按应用选权限，部门页只提供成员入口', async () => {
  const view = name => readFile(new URL('../src/pages/' + name + '.vue', import.meta.url), 'utf8')
  const pages = await Promise.all(['Departments', 'Applications', 'Authorization', 'Constraints', 'Users'].map(view))
  assert.match(pages[0], /部门成员/)
  assert.match(pages[2], /组合分配/)
  assert.match(pages[2], /role-grants\/import/)
  for (const page of pages) assert.doesNotMatch(page, /隔离域|DomainPicker|activeDepartmentId|mongoStorage|\/contexts/)
})
