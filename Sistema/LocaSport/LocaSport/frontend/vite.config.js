import react from '@vitejs/plugin-react'
import process from 'node:process'
import { defineConfig, loadEnv } from 'vite'
import { caminhoApi, destinoApi, removerCabecalhosCliente, rotaProxy } from './proxy-config.js'

// https://vite.dev/config/
export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')
  return {
    plugins: [react()],
    server: {
      proxy: {
        [rotaProxy]: {
          target: destinoApi(env.BACKEND_URL || 'http://localhost:8080'),
          changeOrigin: true,
          rewrite: caminhoApi,
          configure: proxy => proxy.on('proxyReq', removerCabecalhosCliente),
        },
      },
    },
  }
})
