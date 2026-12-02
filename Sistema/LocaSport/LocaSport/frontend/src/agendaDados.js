import { useEffect, useRef, useState } from 'react'
import { consultarReserva } from './dadosReserva'
import { consultarQuadrasArena } from './quadrasArena'

export const estadosAgenda = {
  livre: 'Livre', reservado: 'Reservado', bloqueado: 'Bloqueado', indisponivel: 'Indisponível', interditado: 'Interditada'
}

const LIMITE_CONSULTAS = 4
const VALIDADE_CACHE = 60000
const TAMANHO_CACHE = 120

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
  const token = localStorage.getItem('token')
  const grupos = await consultarEmLotes(arenas, async arena => {
    const quadras = await consultarQuadrasArena(url, arena.id, token, signal)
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

async function consultarAgendaSemanal(url, inicio, ids, cache, signal) {
  return consultarEmLotes(ids, async id => {
    const chave = JSON.stringify([url, inicio, id])
    const salvo = cache.get(chave)
    if (salvo && Date.now() - salvo.instante < VALIDADE_CACHE) return salvo.dados
    const parametros = new URLSearchParams({ inicio, quadraId: id })
    const dados = await consultarReserva(url, '/reservas/painel/agenda?' + parametros, signal)
    if (String(dados?.quadraId) !== id || dados?.dias?.length !== 7 ||
      !dados.dias.every((dia, indice) => dia.data === moverData(inicio, indice) && Array.isArray(dia.eventos))) {
      throw new Error('A API não retornou a semana completa de uma das quadras.')
    }
    signal.throwIfAborted()
    cache.delete(chave)
    const semana = { dias: dados.dias }
    cache.set(chave, { dados: semana, instante: Date.now() })
    if (cache.size > TAMANHO_CACHE) cache.delete(cache.keys().next().value)
    return semana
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
  const parametros = new URLSearchParams({ inicio: coluna.dia, fim: coluna.dia })
  const reservas = await consultarReserva(url, '/reservas/painel?' + parametros, signal)
  if (!Array.isArray(reservas)) throw new Error('A API retornou uma lista de reservas inválida.')
  const candidatas = reservas.filter(reserva => String(reserva.quadraId) === coluna.quadra.id &&
    reserva.data === coluna.dia && minutos(reserva.inicio) === minutos(evento.inicio) &&
    minutos(reserva.fim) === minutos(evento.fim) &&
    (reserva.cliente ?? '') === (evento.descricao ?? '') &&
    reserva.status?.toLowerCase() === evento.status?.toLowerCase())
  return candidatas.length === 1 ? candidatas[0].id : null
}

export function useAgendaSemanal(url, inicio, ids) {
  const cacheRef = useRef(new Map())
  const [tentativa, setTentativa] = useState(0)
  const [resultado, setResultado] = useState(null)
  const chave = JSON.stringify([url, inicio, ids, tentativa])

  useEffect(() => {
    const controle = new AbortController()
    consultarAgendaSemanal(url, inicio, ids ? ids.split(',') : [], cacheRef.current, controle.signal)
      .then(dados => {
        if (!controle.signal.aborted) setResultado({ chave, dados })
      }).catch(erro => {
        if (!controle.signal.aborted) setResultado({ chave, erro: erro.message })
      })
    return () => controle.abort()
  }, [url, inicio, ids, chave])

  const atual = resultado?.chave === chave ? resultado : null
  return {
    dados: atual?.dados, erro: atual?.erro, carregando: !atual,
    recarregar: () => setTentativa(valor => valor + 1)
  }
}
