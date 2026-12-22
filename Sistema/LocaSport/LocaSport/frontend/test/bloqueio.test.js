import test from 'node:test'
import assert from 'node:assert/strict'
import { solicitarBloqueio } from '../src/bloqueioApi.js'

const pedido = { quadra: { id: 2 }, data: '2099-01-01', horaInicio: '09:00', horaFim: '10:00', motivo: 'Obra' }
const reservas = [{ id: 7, inicio: '08:30', fim: '09:30', status: 'Pendente' }]

test('prévia não confirma e uma troca exige nova revisão', async () => {
    const chamadas = []
    const enviar = async (url, opcoes) => {
        assert.equal(url, '/backend/bloqueios')
        chamadas.push(JSON.parse(opcoes.body))
        return Response.json({ reservas: chamadas.length === 1 ? reservas : [{ ...reservas[0], id: 8 }] }, { status: 409 })
    }
    const { impacto } = await solicitarBloqueio(enviar, pedido)
    assert.deepEqual(chamadas, [pedido])
    const nova = await solicitarBloqueio(enviar, impacto.pedido, impacto.reservas)
    assert.deepEqual(chamadas[1], { ...pedido, confirmarCancelamento: true, reservas })
    assert.equal(nova.impacto.mudou, true)
    assert.equal(nova.impacto.reservas[0].id, 8)
    assert.equal(chamadas.length, 2)
})

test('exibe pendências sem prometer a conclusão do estorno', async () => {
    const enviar = async () => Response.json({ canceladas: 1, pendencias: {
        estornosSolicitados: 1, cobrancasEmCancelamento: 2, revisoes: 3
    } }, { status: 201 })
    const { sucesso } = await solicitarBloqueio(enviar, pedido, reservas)
    assert.match(sucesso, /aguardando confirmação: 1/)
    assert.match(sucesso, /em cancelamento: 2/)
    assert.match(sucesso, /revisão: 3/)
})

test('oculta falhas internas e não reenvia quando a lista fica vazia', async () => {
    const falha = await solicitarBloqueio(async () => Response.json({ detail: 'SQL' }, { status: 500 }), pedido)
    assert.doesNotMatch(falha.erro, /SQL/)
    const vazio = await solicitarBloqueio(async () => Response.json({ reservas: [] }, { status: 409 }), pedido, reservas)
    assert.match(vazio.erro, /agenda mudou/)
})
