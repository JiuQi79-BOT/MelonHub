import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'
import Components from 'unplugin-vue-components/vite'
import { AntDesignVueResolver } from 'unplugin-vue-components/resolvers'

const mvc = 'http://127.0.0.1:8080'
const identityRoute = '^/auth/(login|me|api-permissions(/[^/?]+)?|permissions/[^/?]+)([?].*)?$'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, '..', 'MELONHUB_BACKEND_STRATEGY')
  const identity = env.MELONHUB_BACKEND_STRATEGY === 'fullpower' ? 'http://127.0.0.1:8082' : mvc
  return {
    plugins: [vue(), Components({ resolvers: [AntDesignVueResolver({ importStyle: false })] })],
    server: {
      port: 5174, strictPort: true,
      proxy: { [identityRoute]: identity, '/auth/': mvc, '/api': mvc },
    },
    build: {
      // The UI library is one large, rarely changing chunk; pages are split by route.
      chunkSizeWarningLimit: 1600,
      rollupOptions: { output: { manualChunks: { antd: ['ant-design-vue', '@ant-design/icons-vue', 'dayjs'] } } },
    },
  }
})
