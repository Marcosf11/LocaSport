import { test } from 'node:test'
import assert from 'node:assert/strict'
import { createServer } from 'vite'
import { createElement } from 'react'
import { renderToStaticMarkup } from 'react-dom/server'

test('menu de plataforma só aparece para SuperAdmin', async t => {
  const vite = await createServer({
    configFile: false,
    server: { middlewareMode: true, hmr: false, watch: null },
    optimizeDeps: { noDiscovery: true },
    oxc: { jsx: { runtime: 'automatic' } }
  })
  t.after(() => vite.close())
  const { default: Dashboard } = await vite.ssrLoadModule('/src/Dashboard.jsx')
  for (const perfil of ['SuperAdmin', 'Administrador']) {
    const html = renderToStaticMarkup(createElement(Dashboard, { usuario: { nome: 'Teste', perfil } }))
    for (const item of ['Administradores', 'Vínculos e suspensões', 'Pagamentos', 'Dashboard geral']) {
      assert.equal(html.includes(item), perfil === 'SuperAdmin', item)
    }
    for (const item of ['Quadras', 'Reservas', 'Configurações']) assert.ok(html.includes(item))
  }
})
