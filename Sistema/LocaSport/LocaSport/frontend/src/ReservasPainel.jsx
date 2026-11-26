import { useEffect, useState } from 'react'
import './ReservasPainel.css'

function dataISO(data) {
  const mes = String(data.getMonth() + 1).padStart(2, '0')
  const dia = String(data.getDate()).padStart(2, '0')
  return `${data.getFullYear()}-${mes}-${dia}`
}

function formatarData(data) {
  return data ? new Date(`${data}T12:00:00`).toLocaleDateString('pt-BR') : '—'
}

const moeda = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' })
const statusAgenda = new Set(['pendente', 'confirmada', 'ativo'])
const estilosStatus = { confirmada: 'confirmada', pendente: 'pendente', cancelada: 'encerrada', expirada: 'encerrada' }

export default function ReservasPainel({ url, agenda = false }) {
  const hoje = dataISO(new Date())
  const [periodo, setPeriodo] = useState(() => ({
    inicio: agenda ? hoje : `${hoje.slice(0, 7)}-01`,
    fim: agenda ? hoje : dataISO(new Date(Number(hoje.slice(0, 4)), Number(hoje.slice(5, 7)), 0))
  }))
  const [rascunho, setRascunho] = useState(periodo)
  const [status, setStatus] = useState('')
  const [tentativa, setTentativa] = useState(0)
  const [resultado, setResultado] = useState(null)
  const { inicio, fim } = periodo

  useEffect(() => {
    const controle = new AbortController()
    const parametros = new URLSearchParams({ inicio, fim })

    async function carregar() {
      try {
        const resposta = await fetch(`${url}/reservas/painel?${parametros}`, {
          headers: { Authorization: `Bearer ${localStorage.getItem('token')}` },
          signal: controle.signal
        })
        if (!resposta.ok) {
          if ([401, 403].includes(resposta.status)) throw new Error('Sua sessão não tem acesso às reservas. Entre novamente como administrador.')
          if (resposta.status === 400) throw new Error('Selecione um período válido de até 366 dias.')
          throw new Error('Não foi possível carregar as reservas.')
        }
        const dados = await resposta.json()
        if (!Array.isArray(dados)) throw new Error('A API retornou uma lista de reservas inválida.')
        if (!controle.signal.aborted) setResultado({ inicio, fim, tentativa, dados })
      } catch (erro) {
        if (!controle.signal.aborted) setResultado({ inicio, fim, tentativa, erro: erro.message })
      }
    }

    carregar()
    return () => controle.abort()
  }, [url, inicio, fim, tentativa])

  function selecionarDia(dia) {
    if (dia) setPeriodo({ inicio: dia, fim: dia })
  }

  function moverDia(delta) {
    const dia = new Date(`${inicio}T12:00:00`)
    dia.setDate(dia.getDate() + delta)
    selecionarDia(dataISO(dia))
  }

  const carregando = resultado?.inicio !== inicio || resultado?.fim !== fim || resultado?.tentativa !== tentativa
  const erro = carregando ? '' : resultado.erro
  const dados = carregando ? [] : resultado.dados || []
  const statusDisponiveis = [...new Set(dados.map(item => item.status).filter(Boolean))].sort()
  const reservas = agenda
    ? dados.filter(item => statusAgenda.has(item.status?.toLowerCase()))
    : dados.filter(item => !status || item.status === status).reverse()

  return (
    <section className="reservas-painel">
      <header>
        <h1>{agenda ? 'Agenda' : 'Reservas'}</h1>
        <p>{agenda ? 'Horários reservados nas suas arenas' : 'Histórico de reservas das suas arenas'}</p>
      </header>

      {agenda ? (
        <div className="filtros-reservas">
          <button type="button" onClick={() => moverDia(-1)} aria-label="Dia anterior">‹</button>
          <label>Data <input type="date" value={inicio} onChange={evento => selecionarDia(evento.target.value)} /></label>
          <button type="button" onClick={() => moverDia(1)} aria-label="Próximo dia">›</button>
          <button type="button" onClick={() => selecionarDia(hoje)}>Hoje</button>
        </div>
      ) : (
        <form className="filtros-reservas" onSubmit={evento => {
          evento.preventDefault()
          setStatus('')
          setPeriodo(rascunho)
          setTentativa(valor => valor + 1)
        }}>
          <label>De <input type="date" required value={rascunho.inicio} max={rascunho.fim || undefined}
            onChange={evento => setRascunho({ ...rascunho, inicio: evento.target.value })} /></label>
          <label>Até <input type="date" required value={rascunho.fim} min={rascunho.inicio || undefined}
            onChange={evento => setRascunho({ ...rascunho, fim: evento.target.value })} /></label>
          <button type="submit" className="aplicar-reservas">Aplicar período</button>
          <label>Status <select value={status} onChange={evento => setStatus(evento.target.value)}>
            <option value="">Todos</option>
            {statusDisponiveis.map(item => <option key={item}>{item}</option>)}
          </select></label>
        </form>
      )}

      {carregando ? <p role="status">Carregando reservas…</p> : erro ? (
        <div className="erro-reservas" role="alert">
          <p>{erro}</p>
          <button type="button" onClick={() => setTentativa(valor => valor + 1)}>Tentar novamente</button>
        </div>
      ) : reservas.length === 0 ? (
        <p className="reservas-vazias" role="status">
          {agenda ? 'Nenhum horário reservado nesta data.' : 'Nenhuma reserva encontrada para esse período e status.'}
        </p>
      ) : (
        <ul className="lista-reservas-painel">
          {reservas.map(reserva => (
            <li key={reserva.id} className="registro-reserva">
              <div>
                <strong>{reserva.inicio?.slice(0, 5)}–{reserva.fim?.slice(0, 5)}</strong>
                {!agenda && <span>{formatarData(reserva.data)}</span>}
              </div>
              <div><strong>{reserva.quadra}</strong><span>{reserva.arena}</span></div>
              <div><strong>{reserva.cliente || 'Cliente indisponível'}</strong><span>Reserva nº {reserva.id}</span></div>
              {!agenda && <div>
                <strong>{reserva.valor != null ? moeda.format(reserva.valor) : 'Valor indisponível'}</strong>
                {reserva.taxaPaga && <span>Taxa paga</span>}
              </div>}
              <span className={`status-reserva-painel ${estilosStatus[reserva.status?.toLowerCase()] || ''}`}>
                {reserva.status || 'Status indisponível'}
              </span>
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
