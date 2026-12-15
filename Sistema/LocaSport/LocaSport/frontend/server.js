import express from 'express'
import { createProxyMiddleware } from 'http-proxy-middleware'
import { fileURLToPath } from 'node:url'
import { resolve } from 'node:path'
import process from 'node:process'
import { caminhoApi, destinoApi, removerCabecalhosCliente, rotaProxy } from './proxy-config.js'

const dist = fileURLToPath(new URL('./dist/', import.meta.url))
const padraoProxy = new RegExp(rotaProxy)

export function criarServidor(backendUrl) {
  const app = express()
  app.disable('x-powered-by')
  app.use(createProxyMiddleware({
    target: destinoApi(backendUrl),
    changeOrigin: true,
    pathFilter: caminho => padraoProxy.test(caminho),
    pathRewrite: caminhoApi,
    proxyTimeout: 30_000,
    timeout: 35_000,
    on: {
      proxyReq: removerCabecalhosCliente,
      error: (_erro, _req, res) => {
        if (!res.headersSent) res.writeHead(502, { 'Content-Type': 'text/plain; charset=utf-8' })
        res.end('API temporariamente indisponível.')
      },
    },
  }))
  app.use(express.static(dist))
  app.get('/{*rota}', (_req, res) => res.sendFile('index.html', { root: dist }))
  return app
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  criarServidor(process.env.BACKEND_URL).listen(Number(process.env.PORT || 8080), '0.0.0.0')
}
