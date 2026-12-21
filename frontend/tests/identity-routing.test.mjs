import { test } from 'node:test'
import assert from 'node:assert/strict'
import { loadConfigFromFile } from 'vite'

test('三种开发策略只对 FullPower 的五条身份路径分流，管理与退出保留 MVC', async () => {
  const previous = process.env.MELONHUB_BACKEND_STRATEGY
  try {
    for (const strategy of ['structured', 'ddd', 'fullpower']) {
      process.env.MELONHUB_BACKEND_STRATEGY = strategy
      const { config } = await loadConfigFromFile({ command: 'serve', mode: 'development' })
      const routes = Object.entries(config.server.proxy)
      const upstream = path => routes.find(([key]) =>
        key.startsWith('^') ? new RegExp(key).test(path) : path.startsWith(key))?.[1]
      for (const path of ['/auth/login', '/auth/me?system=a', '/auth/api-permissions',
        '/auth/api-permissions/course.list', '/auth/permissions/course.read?system=a']) {
        assert.equal(upstream(path), strategy === 'fullpower' ? 'http://127.0.0.1:8082' : 'http://127.0.0.1:8080')
      }
      for (const path of ['/auth/logout', '/auth/permissions', '/auth/me/extra', '/api/auth/console/login']) {
        assert.equal(upstream(path), 'http://127.0.0.1:8080')
      }
    }
  } finally {
    if (previous === undefined) delete process.env.MELONHUB_BACKEND_STRATEGY
    else process.env.MELONHUB_BACKEND_STRATEGY = previous
  }
})
