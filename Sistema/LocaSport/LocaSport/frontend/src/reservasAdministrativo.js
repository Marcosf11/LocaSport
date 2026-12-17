import { useCallback, useEffect, useRef, useState } from 'react'
import { consultarReserva } from './dadosReserva'

const horarioLocal = new Intl.DateTimeFormat('sv-SE', {
  timeZone: 'America/Sao_Paulo', year: 'numeric', month: '2-digit', day: '2-digit',
  hour: '2-digit', minute: '2-digit', second: '2-digit', hourCycle: 'h23'
})

export const normalizar = valor => String(valor ?? '').normalize('NFD').replace(/\p{M}/gu, '').trim().toLowerCase()
export const agoraLocal = () => horarioLocal.format(new Date()).replace(' ', 'T')
export const abasReservas = ['Próximas', 'Pendentes', 'Histórico']

export function useRelogioReservas() {
  const [agora, setAgora] = useState(agoraLocal)
  useEffect(() => {
    const atualizar = () => setAgora(agoraLocal())
    const timer = window.setInterval(atualizar, 15000)
    window.addEventListener('focus', atualizar)
    return () => {
      window.clearInterval(timer)
      window.removeEventListener('focus', atualizar)
    }
  }, [])
  return agora
}

export function apresentarReserva(reserva, agora) {
  const status = normalizar(reserva.statusReserva)
  if (reserva.expiracaoAutomatica) return { aba: 'Histórico', rotulo: 'Expirada' }
  if (status === 'confirmada' && reserva.data && reserva.fim) {
    const fim = reserva.fim.length === 5 ? reserva.fim + ':00' : reserva.fim.slice(0, 8)
    if (reserva.data + 'T' + fim > agora) return { aba: 'Próximas', rotulo: 'Confirmada' }
    return { aba: 'Histórico', rotulo: 'Concluída' }
  }
  if (status === 'pendente' || status.startsWith('aguardando ')) {
    return { aba: 'Pendentes', rotulo: reserva.statusReserva }
  }
  return { aba: 'Histórico', rotulo: reserva.statusReserva || 'Status indisponível' }
}

export const compararReservas = (a, b) =>
  (a.data ?? '').localeCompare(b.data ?? '') || (a.inicio ?? '').localeCompare(b.inicio ?? '') || a.id - b.id

export function consultarRelatorioReservas(url, filtros, signal) {
  const parametros = new URLSearchParams(Object.entries(filtros).filter(([, valor]) => valor != null && valor !== ''))
  return consultarReserva(url, '/reservas/painel/relatorio?' + parametros, signal)
}

export function consultarOpcoesReservas(url, signal) {
  return consultarReserva(url, '/reservas/painel/relatorio/opcoes', signal)
}

export function useConsultaAdministrativa(chave, consultar, intervalo = 0, atraso = 0) {
  const [resultado, setResultado] = useState(null)
  const recarga = useRef(null)
  const recarregar = useCallback(() => recarga.current?.(), [])

  useEffect(() => {
    const controle = new AbortController()
    let emAndamento = false
    let recargaPendente = false
    let ultimaConsulta = 0

    async function atualizar(forcar = false) {
      if (controle.signal.aborted) return
      if (emAndamento) {
        if (forcar) recargaPendente = true
        return
      }
      if (!forcar && (document.hidden || Date.now() - ultimaConsulta < 1000)) return
      emAndamento = true
      ultimaConsulta = Date.now()
      try {
        const dados = await consultar(controle.signal)
        if (!controle.signal.aborted) setResultado({ chave, dados })
      } catch (erro) {
        if (!controle.signal.aborted) {
          setResultado(anterior => anterior?.chave === chave && anterior.dados != null
            ? anterior : { chave, erro: erro.message })
        }
      } finally {
        emAndamento = false
        if (recargaPendente && !controle.signal.aborted) {
          recargaPendente = false
          atualizar(true)
        }
      }
    }

    const atualizarVisivel = () => atualizar()
    recarga.current = () => atualizar(true)
    const inicial = window.setTimeout(recarregar, atraso)
    const timer = intervalo ? window.setInterval(atualizarVisivel, intervalo) : undefined
    if (intervalo) {
      window.addEventListener('focus', atualizarVisivel)
      document.addEventListener('visibilitychange', atualizarVisivel)
    }
    return () => {
      controle.abort()
      window.clearTimeout(inicial)
      recarga.current = null
      window.clearInterval(timer)
      window.removeEventListener('focus', atualizarVisivel)
      document.removeEventListener('visibilitychange', atualizarVisivel)
    }
  }, [chave, consultar, intervalo, atraso, recarregar])

  const atual = resultado?.chave === chave ? resultado : null
  return { dados: atual?.dados, erro: atual?.erro, carregando: !atual, recarregar }
}
