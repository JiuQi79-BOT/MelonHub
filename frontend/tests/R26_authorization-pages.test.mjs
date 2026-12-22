import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'

const PAGES = ['Departments', 'Applications', 'Authorization', 'Constraints', 'Users']

test('R26 全局授权页提供按应用选权限和组合分配，部门页提供成员入口', async () => {
  const pages = await Promise.all(PAGES.map(name => readFile(new URL('../src/pages/' + name + '.vue', import.meta.url), 'utf8')))
  assert.match(pages[0], /部门成员/)
  assert.match(pages[2], /组合分配/)
  assert.match(pages[2], /role-grants\/import/)
  for (const page of pages) assert.doesNotMatch(page, /隔离域|DomainPicker|activeDepartmentId|mongoStorage|\/contexts/)
})
