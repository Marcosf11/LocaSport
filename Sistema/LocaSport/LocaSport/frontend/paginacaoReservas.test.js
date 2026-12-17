import { test } from 'node:test'
import assert from 'node:assert/strict'
import { caminhoPainel, consultaRelatorio, validarExportacao } from './src/paginacaoReservas.js'

test('painel envia página, aba e filtros preenchidos sem alterar a busca', () => {
  const caminho = caminhoPainel('Histórico', 3, 12, { arena: '1', quadra: '', inicio: '2025-01-01' }, ' #2 & João ')
  const url = new URL(caminho, 'https://example.invalid')
  assert.deepEqual(Object.fromEntries(url.searchParams), {
    aba: 'Histórico', pagina: '3', tamanho: '12', arena: '1', inicio: '2025-01-01', busca: '#2 & João'
  })
})

const dados = { registros: [{ id: 1 }, { id: 2 }], indicadores: { total: 2 }, limiteExportacao: 2 }

test('aceita arquivo no limite', () => assert.doesNotThrow(() => validarExportacao(dados)))
test('recusa exportação parcial ou com IDs repetidos', () => {
  assert.throws(() => validarExportacao({ ...dados, registros: [{ id: 1 }] }), /incompleto/)
  assert.throws(() => validarExportacao({ ...dados, registros: [{ id: 1 }, { id: 1 }] }), /incompleto/)
})
test('orienta a restringir filtros acima do limite', () => {
  assert.throws(() => validarExportacao({ ...dados, limiteExportacao: 1 }), /Restrinja/)
})

test('página e ordenação reaproveitam indicadores', () => {
  const a = consultaRelatorio({ arena: '4' }, 0, 0, false)
  const b = consultaRelatorio({ arena: '4' }, 0, 1, true)
  assert.equal(a.chave, b.chave)
  assert.notEqual(a.pagina, b.pagina)
  assert.match(b.pagina, /relatorio\/pagina\?/)
})

test('atualização e filtros invalidam os indicadores', () => {
  const inicial = consultaRelatorio({}, 0, 0, false)
  assert.notEqual(inicial.chave, consultaRelatorio({}, 1, 0, false).chave)
  assert.notEqual(inicial.chave, consultaRelatorio({ cliente: 'Ana' }, 0, 0, false).chave)
})

test('página e relatório completo enviam os mesmos parâmetros', () => {
  const pedido = consultaRelatorio({ inicio: '2026-01-01', cliente: ' João & Ana ', arena: '' }, 1, 2, true)
  assert.equal(pedido.pagina.split('?')[1], pedido.completo.split('?')[1])
  assert.equal(new URLSearchParams(pedido.chave).get('cliente'), 'João & Ana')
})
