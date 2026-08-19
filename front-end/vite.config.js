import { fileURLToPath, URL } from 'node:url'
import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')
  const localTarget = (name, port) => env[`VITE_LOCAL_${name}_URL`] || `http://127.0.0.1:${port}`
  const proxy = (target, ws = false) => ({ target, changeOrigin: true, ws })
  const localProxy = {
    '/api/v1/auth': proxy(localTarget('AUTH', 8101)),
    '/api/v1/customer-auth': proxy(localTarget('AUTH', 8101)),
    '/api/v1/platform': proxy(localTarget('ORGANIZATION', 8102)),
    '/api/v1/organizations': proxy(localTarget('ORGANIZATION', 8102)),
    '/api/v1/memberships': proxy(localTarget('ORGANIZATION', 8102)),
    '/api/v1/vehicles': proxy(localTarget('VEHICLE', 8104)),
    '/api/v1/pre-owned-vehicles': proxy(localTarget('VEHICLE', 8104)),
    '/api/v1/leads': proxy(localTarget('LEAD', 8105)),
    '/api/v1/auctions': proxy(localTarget('AUCTION', 8106)),
    '/api/v1/flash-sales': proxy(localTarget('FLASH_SALE', 8107)),
    '/api/v1/roles': proxy(localTarget('PERMISSION', 8103)),
    '/api/v1/role-bindings': proxy(localTarget('PERMISSION', 8103)),
    '/api/v1/permissions': proxy(localTarget('PERMISSION', 8103)),
    '/api/v1/relationships': proxy(localTarget('PERMISSION', 8103)),
    '/api/v1/audits': proxy(localTarget('PERMISSION', 8103)),
    '/api/v1/modeler': proxy(localTarget('PERMISSION', 8103)),
    '/api/v1/abac': proxy(localTarget('PERMISSION', 8103)),
    '/api/v1/agent': proxy(localTarget('AGENT', 8110)),
    '/ws/auctions': proxy(localTarget('AUCTION', 8106), true),
  }

  return {
    plugins: [vue()],
    resolve: { alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) } },
    server: {
      port: 5173,
      // 开发环境所有请求固定直连本地微服务，不经 API 网关。
      proxy: localProxy,
    },
    test: {
      environment: 'jsdom',
      setupFiles: ['./src/test/setup.js'],
      include: ['src/**/*.test.js'],
      clearMocks: true,
    },
  }
})
