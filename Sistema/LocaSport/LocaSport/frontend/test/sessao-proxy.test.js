import assert from 'node:assert/strict'
import { Buffer } from 'node:buffer'
import { createServer } from 'node:http'
import { once } from 'node:events'
import { test } from 'node:test'
import { criarServidor } from '../server.js'
import { destinoApi } from '../proxy-config.js'
import { limparAutenticacaoAntiga, requisicaoApi } from '../src/auth.js'

test('proxy preserva caminho, query, upload e cookies rumo ao destino configurado', async t => {
  const upstream = createServer(async (req, res) => {
    const partes = []
    for await (const parte of req) partes.push(parte)
    res.setHeader('Set-Cookie', 'sessao=teste; Secure; HttpOnly; Path=/; SameSite=Lax')
    res.end(JSON.stringify({ caminho: req.url, metodo: req.method, headers: req.headers,
      corpo: Buffer.concat(partes).toString() }))
  }).listen(0, '127.0.0.1')
  t.after(() => upstream.close())
  await once(upstream, 'listening')
  const proxy = criarServidor('http://127.0.0.1:' + upstream.address().port).listen(0, '127.0.0.1')
  t.after(() => proxy.close())
  await once(proxy, 'listening')
  const origem = 'http://127.0.0.1:' + proxy.address().port
  const dados = new FormData()
  dados.set('arquivo', new Blob(['foto-local'], { type: 'image/png' }), 'foto.png')
  const resposta = await fetch(origem + '/backend/quadras/10/foto?tipo=perfil', {
    method: 'POST',
    body: dados,
    headers: { Cookie: 'sessao=teste', 'X-CSRF-TOKEN': 'csrf-teste', Authorization: 'Bearer ignorado',
      'X-Forwarded-Host': 'destino-externo.example' },
  })
  assert.equal(resposta.status, 200)
  assert.match(resposta.headers.get('set-cookie'), /HttpOnly/)
  const chegada = await resposta.json()
  assert.equal(chegada.caminho, '/quadras/10/foto?tipo=perfil')
  assert.equal(chegada.metodo, 'POST')
  assert.equal(chegada.headers.cookie, 'sessao=teste')
  assert.equal(chegada.headers['x-csrf-token'], 'csrf-teste')
  assert.equal(chegada.headers.authorization, undefined)
  assert.equal(chegada.headers['x-forwarded-host'], undefined)
  assert.match(chegada.corpo, /foto-local/)
  assert.equal((await fetch(origem + '/')).status, 200)
})

test('proxy aceita somente origem definida em configuração', () => {
  for (const destino of ['https://user:pass@example.org', 'https://example.org/path',
    'http://example.org', 'file:///tmp', '//example.org']) {
    assert.throws(() => destinoApi(destino))
  }
  assert.equal(destinoApi('https://api.example.org'), 'https://api.example.org')
})

test('web apaga sessão antiga e envia cookie e CSRF sem escrever credenciais no storage', async t => {
  const antigo = new Map([['token', 'legado'], ['usuario', 'legado'], ['preferencia', 'tema']])
  const aba = new Map([['locasport_token', 'legado'], ['locasport_usuario', 'legado']])
  const requisicoes = []
  const fetchOriginal = globalThis.fetch
  globalThis.window = { location: { origin: 'https://admin.example.org' },
    localStorage: { removeItem: chave => antigo.delete(chave) },
    sessionStorage: { removeItem: chave => aba.delete(chave) } }
  globalThis.fetch = async (url, opcoes) => {
    requisicoes.push([String(url), opcoes])
    return Response.json({ token: 'csrf-teste' })
  }
  t.after(() => {
    delete globalThis.window
    globalThis.fetch = fetchOriginal
  })
  limparAutenticacaoAntiga()
  await requisicaoApi('/auth/logout', { method: 'POST' })
  assert.deepEqual([...antigo], [['preferencia', 'tema']])
  assert.equal(aba.size, 0)
  assert.equal(requisicoes[0][0], '/backend/auth/csrf')
  assert.equal(requisicoes[1][0], 'https://admin.example.org/backend/auth/logout')
  assert.equal(requisicoes[1][1].headers.get('x-csrf-token'), 'csrf-teste')
  assert.equal(requisicoes[1][1].credentials, 'same-origin')
  await assert.rejects(requisicaoApi('//externo.example'))
})
