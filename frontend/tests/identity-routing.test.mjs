import { test } from 'node:test'
import assert from 'node:assert/strict'
import { loadConfigFromFile } from 'vite'
import { mkdir, mkdtemp, rmdir } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { fileURLToPath } from 'node:url'

const CONFIG_FILE = fileURLToPath(new URL('../vite.config.ts', import.meta.url))
const STRATEGY_KEY = 'MELONHUB_BACKEND_STRATEGY'
const MVC = 'http://127.0.0.1:8080'
const NETTY = 'http://127.0.0.1:8082'
const STRATEGIES = [
  { strategy: 'structured', identity: MVC },
  { strategy: 'ddd', identity: MVC },
  { strategy: 'fullpower', identity: NETTY },
]
const IDENTITY_PATHS = [
  '/auth/login', '/auth/login?',
  '/auth/me', '/auth/me?system=a',
  '/auth/permissions/A', '/auth/permissions/course.read?system=a',
  '/auth/api-permissions', '/auth/api-permissions?application=a',
  '/auth/api-permissions/A', '/auth/api-permissions/course.list', '/auth/api-permissions/course.list?system=a',
]
const MVC_PATHS = [
  '/auth/logout', '/auth/logout?system=a', '/auth/permissions', '/auth/permissions/',
  '/auth/api-permissions/', '/auth/api-permissions/A/B', '/auth/permissions/A/B',
  '/auth/me/extra', '/auth/login/extra', '/api/auth/console/login', '/api/admin/audit/runtime',
]
const UNPROXIED_PATHS = ['/authorize', '/assets/app.js']

test('R39 FullPower 转发五条身份路径至 Netty，其余身份和管理入口继续走 MVC', async () => {
  const previous = process.env[STRATEGY_KEY]
  const originalDirectory = process.cwd()
  const isolatedDirectory = await mkdtemp(join(tmpdir(), 'melonhub-proxy-test-'))
  const childDirectory = join(isolatedDirectory, 'frontend')
  await mkdir(childDirectory)
  const configEnv = { command: 'serve', mode: 'development' }
  try {
    // Vite 按当前目录找父目录环境文件；使用独立空目录和显式策略。
    process.chdir(childDirectory)
    for (const { strategy, identity } of STRATEGIES) {
      process.env[STRATEGY_KEY] = strategy
      const { config } = await loadConfigFromFile(configEnv, CONFIG_FILE)
      const routes = Object.entries(config.server.proxy)
      const upstream = path => routes.find(([key]) =>
        key.startsWith('^') ? new RegExp(key).test(path) : path.startsWith(key))?.[1]
      for (const path of IDENTITY_PATHS) assert.equal(upstream(path), identity, strategy + ' ' + path)
      for (const path of MVC_PATHS) assert.equal(upstream(path), MVC, strategy + ' ' + path)
      for (const path of UNPROXIED_PATHS) assert.equal(upstream(path), undefined, strategy + ' ' + path)
    }
  } finally {
    if (previous === undefined) delete process.env[STRATEGY_KEY]
    else process.env[STRATEGY_KEY] = previous
    process.chdir(originalDirectory)
    await rmdir(childDirectory)
    await rmdir(isolatedDirectory)
  }
})
