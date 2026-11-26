import { useEffect, useState } from 'react'
import './ReservasPainel.css'
import './AgendaPainel.css'

const tipos = { livre: 'Livre', reservado: 'Reservado', bloqueado: 'Bloqueado' }
const diaCurto = new Intl.DateTimeFormat('pt-BR', { weekday: 'short', day: '2-digit', month: '2-digit' })

function inicioDaSemana(data) {
  const inicio = new Date(data)
  inicio.setDate(inicio.getDate() - (inicio.getDay() + 6) % 7)
  return inicio
}

function iso(data) {
  return [data.getFullYear(), data.getMonth() + 1, data.getDate()]
    .map(numero => String(numero).padStart(2, '0')).join('-')
}

export default function AgendaPainel({ url }) {
  const [inicio, setInicio] = useState(() => iso(inicioDaSemana(new Date())))
  const [quadra, setQuadra] = useState('')
  const [tentativa, setTentativa] = useState(0)
  const [resultado, setResultado] = useState(null)
  const chave = `${inicio}:${quadra}:${tentativa}`

  useEffect(() => {
    const controle = new AbortController()
    const parametros = new URLSearchParams({ inicio })
    if (quadra) parametros.set('quadraId', quadra)

    async function carregar() {
      try {
        const resposta = await fetch(`${url}/reservas/painel/agenda?${parametros}`, {
          headers: { Authorization: `Bearer ${localStorage.getItem('token')}` },
          signal: controle.signal
        })
        if (!resposta.ok) {
          if (resposta.status === 401 || resposta.status === 403) {
            throw new Error('Entre novamente como administrador para carregar a agenda.')
          }
          throw new Error('Não foi possível carregar a agenda.')
        }
        const dados = await resposta.json()
        if (!controle.signal.aborted) setResultado({ chave, dados })
      } catch (erro) {
        if (!controle.signal.aborted) setResultado({ chave, erro: erro.message })
      }
    }

    carregar()
    return () => controle.abort()
  }, [url, chave, inicio, quadra])

  const quadras = resultado?.dados?.quadras ?? []
  const selecionada = quadra || String(resultado?.dados?.quadraId ?? '')
  const carregando = resultado?.chave !== chave
  const fim = new Date(`${inicio}T12:00:00`)
  fim.setDate(fim.getDate() + 6)

  function moverSemana(direcao) {
    const semana = new Date(`${inicio}T12:00:00`)
    semana.setDate(semana.getDate() + direcao * 7)
    setInicio(iso(semana))
  }

  return (
    <section className="reservas-painel">
      <header>
        <h1>Agenda semanal</h1>
        <p>{new Date(`${inicio}T12:00:00`).toLocaleDateString('pt-BR')} a {fim.toLocaleDateString('pt-BR')}</p>
      </header>
      <div className="filtros-reservas">
        <button type="button" onClick={() => moverSemana(-1)}>‹ Semana anterior</button>
        <button type="button" onClick={() => setInicio(iso(inicioDaSemana(new Date())))}>Semana atual</button>
        <button type="button" onClick={() => moverSemana(1)}>Próxima semana ›</button>
        <label>Quadra
          <select value={selecionada} disabled={!quadras.length} onChange={evento => setQuadra(evento.target.value)}>
            {!quadras.length && <option value="">Selecione uma quadra</option>}
            {quadras.map(item => <option key={item.id} value={item.id}>{item.arena} · {item.nome}</option>)}
          </select>
        </label>
      </div>

      {carregando ? <p role="status">Carregando agenda…</p> : resultado.erro ? (
        <div className="erro-reservas" role="alert">
          <p>{resultado.erro}</p>
          <button type="button" onClick={() => {
            setQuadra('')
            setTentativa(valor => valor + 1)
          }}>Tentar novamente</button>
        </div>
      ) : !resultado.dados.dias.length ? (
        <p className="reservas-vazias">Nenhuma quadra disponível para exibir na agenda.</p>
      ) : (
        <>
          <ul className="legenda-agenda" aria-label="Legenda">
            {Object.entries(tipos).map(([tipo, nome]) => <li key={tipo} className={`agenda-${tipo}`}>{nome}</li>)}
          </ul>
          <div className="grade-agenda">
            {resultado.dados.dias.map(dia => (
              <section key={dia.data} className="dia-agenda">
                <h2>{diaCurto.format(new Date(`${dia.data}T12:00:00`))}</h2>
                {dia.eventos.length === 0 ? <p>Sem horários nesta data.</p> : (
                  <ul>
                    {dia.eventos.map((evento, indice) => (
                      <li key={indice} className={`agenda-${evento.tipo}`}>
                        <strong>{evento.inicio?.slice(0, 5)}–{evento.fim?.slice(0, 5)}</strong>
                        <span>{tipos[evento.tipo]}{evento.status && ` · ${evento.status}`}</span>
                        {evento.descricao && <span>{evento.descricao}</span>}
                      </li>
                    ))}
                  </ul>
                )}
              </section>
            ))}
          </div>
        </>
      )}
    </section>
  )
}
