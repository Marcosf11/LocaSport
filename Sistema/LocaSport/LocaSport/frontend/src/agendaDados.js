import { useCallback } from 'react'
import { useConsultaAdministrativa } from './reservasAdministrativo'
import { consultarReserva } from './dadosReserva'
import { consultarQuadrasArena } from './quadrasArena'

export const estadosAgenda = {
  livre: 'Livre', reservado: 'Reservado', bloqueado: 'Bloqueado', indisponivel: 'Indisponível', interditado: 'Interditada'
}

const LIMITE_CONSULTAS = 4

export const dataAgenda = dia => new Date(dia + 'T12:00:00Z')
export const rotuloData = (dia, opcoes) => dataAgenda(dia).toLocaleDateString('pt-BR', { timeZone: 'UTC', ...opcoes })
export const horaAgenda = hora => Array.isArray(hora)
  ? hora.slice(0, 2).map(valor => String(valor).padStart(2, '0')).join(':')
  : hora?.slice(0, 5) ?? '—'

export function moverData(dia, quantidade) {
  const data = dataAgenda(dia)
  data.setUTCDate(data.getUTCDate() + quantidade)
  return data.toISOString().slice(0, 10)
}

export const segundaDaSemana = dia => moverData(dia, -((dataAgenda(dia).getUTCDay() + 6) % 7))

async function consultarEmLotes(itens, executar, signal) {
  let indice = 0
  let falhou = false
  const respostas = []
  async function fila() {
    while (indice < itens.length && !signal.aborted && !falhou) {
      const atual = indice++
      try {
        respostas[atual] = await executar(itens[atual])
      } catch (erro) {
        falhou = true
        throw erro
      }
    }
  }
  const resultados = await Promise.allSettled(Array.from({ length: Math.min(LIMITE_CONSULTAS, itens.length) }, fila))
  const falha = resultados.find(resultado => resultado.status === 'rejected')
  if (falha) throw falha.reason
  signal.throwIfAborted()
  return respostas
}

export async function consultarEscopoAgenda(url, signal) {
  const arenas = await consultarReserva(url, '/arenas', signal)
  if (!Array.isArray(arenas)) throw new Error('A API retornou uma lista de arenas inválida.')
  const grupos = await consultarEmLotes(arenas, async arena => {
    const quadras = await consultarQuadrasArena(url, arena.id, signal)
    if (!Array.isArray(quadras)) throw new Error('Não foi possível identificar as quadras da arena.')
    return quadras.map(quadra => ({
      id: String(quadra.id),
      nome: quadra.descricao,
      arenaId: String(arena.id),
      arena: arena.nome,
      status: quadra.status?.descricao
    }))
  }, signal)
  return { arenas, quadras: grupos.flat() }
}

async function consultarAgendaSemanal(url, inicio, ids, signal) {
  return consultarEmLotes(ids, async id => {
    const parametros = new URLSearchParams({ inicio, quadraId: id })
    const dados = await consultarReserva(url, '/reservas/painel/agenda?' + parametros, signal)
    if (String(dados?.quadraId) !== id || dados?.dias?.length !== 7 ||
      !dados.dias.every((dia, indice) => dia.data === moverData(inicio, indice) && Array.isArray(dia.eventos))) {
      throw new Error('A API não retornou a semana completa de uma das quadras.')
    }
    signal.throwIfAborted()
    return { dias: dados.dias }
  }, signal)
}

function minutos(hora) {
  const partes = Array.isArray(hora) ? hora : hora?.split(':')
  if (!partes || partes.length < 2) return NaN
  return Number(partes[0]) * 60 + Number(partes[1]) + Number(partes[2] ?? 0) / 60
}

export function prepararEventos(eventos) {
  return eventos.map(evento => {
    const inicioMin = minutos(evento.inicio)
    const fimMin = minutos(evento.fim)
    return { ...evento, inicioMin, fimMin: fimMin === 0 && inicioMin > 0 ? 1440 : fimMin }
  }).filter(({ inicioMin, fimMin }) => inicioMin >= 0 && fimMin > inicioMin && fimMin <= 1440)
    .sort((a, b) => a.inicioMin - b.inicioMin || a.fimMin - b.fimMin)
}

export function distribuirEventos(eventos) {
  const grupos = []
  let atual = null
  for (const evento of eventos) {
    if (!atual || evento.inicioMin >= atual.fim) {
      atual = { fim: evento.fimMin, faixas: [], eventos: [] }
      grupos.push(atual)
    }
    const faixaLivre = atual.faixas.findIndex(fim => fim <= evento.inicioMin)
    const faixa = faixaLivre < 0 ? atual.faixas.length : faixaLivre
    atual.faixas[faixa] = evento.fimMin
    atual.fim = Math.max(atual.fim, evento.fimMin)
    atual.eventos.push({ ...evento, faixa })
  }
  return grupos.flatMap(grupo => grupo.eventos.map(evento => ({ ...evento, totalFaixas: grupo.faixas.length })))
}

export async function identificarReservaAgenda(url, evento, coluna, signal) {
  const parametros = new URLSearchParams({ inicio: coluna.dia, fim: coluna.dia, quadraId: coluna.quadra.id, tamanho: 100 })
  const candidatas = []
  for (let pagina = 0; ; pagina++) {
    parametros.set('pagina', pagina)
    const reservas = await consultarReserva(url, '/reservas/painel?' + parametros, signal)
    if (!Array.isArray(reservas)) throw new Error('A API retornou uma lista de reservas inválida.')
    candidatas.push(...reservas.filter(reserva => String(reserva.quadraId) === coluna.quadra.id &&
      reserva.data === coluna.dia && minutos(reserva.inicio) === minutos(evento.inicio) &&
      minutos(reserva.fim) === minutos(evento.fim) &&
      (reserva.cliente ?? '') === (evento.descricao ?? '') &&
      reserva.status?.toLowerCase() === evento.status?.toLowerCase()))
    if (reservas.length < 100 || candidatas.length > 1) break
  }
  return candidatas.length === 1 ? candidatas[0].id : null
}

export function useAgendaSemanal(url, inicio, ids) {
  const consultar = useCallback(signal => consultarAgendaSemanal(url, inicio, ids ? ids.split(',') : [], signal),
    [url, inicio, ids])
  return useConsultaAdministrativa(JSON.stringify([url, inicio, ids]), consultar, 30000)
}
