
import { useState, useEffect, useRef } from 'react'
import './Dashboard.css'
import Arena from './Arena'
import Relatorios from './Relatorios'
import Configuracoes from './Configuracoes'
import CadastroAdministrador from './CadastroAdministrador'
import ReservasPainel from './ReservasPainel'
import AgendaPainel from './AgendaPainel'

function Dashboard({ usuario, onSair, onUsuarioAtualizado }) {
  const [paginaAtual, definirPagina] = useState('dashboard')
  const edicaoContaRef = useRef({ pendente: false, salvando: false })

  function podeSairDaConta() {
    const { pendente, salvando } = edicaoContaRef.current
    return !salvando && (!pendente || window.confirm('Descartar as alterações não salvas?'))
  }

  function setPaginaAtual(pagina) {
    if (pagina !== paginaAtual && podeSairDaConta()) definirPagina(pagina)
  }
  const [acaoArena, setAcaoArena] = useState('')
  const [reservasHoje, setReservasHoje] = useState('--')
  const [quadrasAtivas, setQuadrasAtivas] = useState('--')
  const [erroDashboard, setErroDashboard] = useState('')
  const [reservasPendentes, setReservasPendentes] = useState('--')

  const [reservasSemana, setReservasSemana] = useState([])
  const [proximasReservas, setProximasReservas] = useState([])

  const [situacaoQuadras, setSituacaoQuadras] = useState({
    disponiveis: 0,
    ocupadas: 0,
    bloqueadas: 0
  })

  const url = 'https://locasport-api-b8c2gagrd8hqhmc9.southafricanorth-01.azurewebsites.net'

  // DADOS DO GRAFICO SEMANAL

  const diasSemana = ['Seg', 'Ter', 'Qua', 'Qui', 'Sex', 'Sáb', 'Dom']

  const hoje = new Date()
  const diaSemana = hoje.getDay()
  const diferencaSegunda = diaSemana === 0 ? -6 : 1 - diaSemana

  const segunda = new Date(hoje)
  segunda.setDate(hoje.getDate() + diferencaSegunda)

  const dadosGraficoSemana = diasSemana.map((dia, indice) => {
    const data = new Date(segunda)
    data.setDate(segunda.getDate() + indice)

    const ano = data.getFullYear()
    const mes = String(data.getMonth() + 1).padStart(2, '0')
    const diaMes = String(data.getDate()).padStart(2, '0')

    const dataFormatada = `${ano}-${mes}-${diaMes}`

    const registro = reservasSemana.find(
      item => item[0] === dataFormatada
    )

    return {
      dia,
      quantidade: registro ? Number(registro[1]) : 0
    }
  })

  const maiorQuantidade = Math.max(
    ...dadosGraficoSemana.map(item => item.quantidade),
    1
  )

  // QUADRAS ATIVAS

  async function carregarQuadrasAtivas() {
    try {
      const token = localStorage.getItem('token')

      const respostaArenas = await fetch(`${url}/arenas`, {
        headers: {
          Authorization: `Bearer ${token}`
        }
      })

      if (!respostaArenas.ok) {
        throw new Error('Não foi possível carregar as arenas.')
      }

      const arenas = await respostaArenas.json()

      const resultados = await Promise.all(
        arenas.map(async (arena) => {
          const resposta = await fetch(
            `${url}/quadras/arena/${arena.id}`,
            {
              headers: {
                Authorization: `Bearer ${token}`
              }
            }
          )

          if (!resposta.ok) {
            throw new Error('Não foi possível carregar as quadras.')
          }

          return resposta.json()
        })
      )

      const todasQuadras = resultados.flat()

      const totalAtivas = todasQuadras.filter(
        quadra =>
          quadra.status?.descricao?.trim().toLowerCase() === 'ativa'
      ).length

      setQuadrasAtivas(totalAtivas)

    } catch (erro) {
      setErroDashboard(erro.message)
      setQuadrasAtivas('--')
    }
  }

  // RESERVAS DE HOJE

  async function carregarReservasHoje() {
    try {
      const token = localStorage.getItem('token')

      const resposta = await fetch(`${url}/reservas/dashboard/hoje`, {
        headers: {
          Authorization: `Bearer ${token}`
        }
      })

      if (!resposta.ok) {
        throw new Error('Não foi possível carregar as reservas de hoje.')
      }

      const total = await resposta.json()
      setReservasHoje(total)

    } catch (erro) {
      setReservasHoje('--')
      setErroDashboard(erro.message)
    }
  }

  // RESERVAS PENDENTES

  async function carregarReservasPendentes() {
    try {
      const token = localStorage.getItem('token')

      const resposta = await fetch(`${url}/reservas/dashboard/pendentes`, {
        headers: {
          Authorization: `Bearer ${token}`
        }
      })

      if (!resposta.ok) {
        throw new Error('Não foi possível carregar as reservas pendentes.')
      }

      const total = await resposta.json()
      setReservasPendentes(total)

    } catch (erro) {
      setReservasPendentes('--')
      setErroDashboard(erro.message)
    }
  }

  // RESERVAS DA SEMANA

  async function carregarReservasSemana() {
    try {
      const token = localStorage.getItem('token')

      const resposta = await fetch(`${url}/reservas/dashboard/semana`, {
        headers: {
          Authorization: `Bearer ${token}`
        }
      })

      if (!resposta.ok) {
        throw new Error('Não foi possível carregar as reservas da semana.')
      }

      const dados = await resposta.json()
      setReservasSemana(dados)

    } catch (erro) {
      setReservasSemana([])
      setErroDashboard(erro.message)
    }
  }

  // PROXIMAS RESERVAS

  async function carregarProximasReservas() {
    try {
      const token = localStorage.getItem('token')

      const resposta = await fetch(`${url}/reservas/dashboard/proximas`, {
        headers: {
          Authorization: `Bearer ${token}`
        }
      })

      if (!resposta.ok) {
        throw new Error('Não foi possível carregar as próximas reservas.')
      }

      const dados = await resposta.json()
      setProximasReservas(dados)

    } catch (erro) {
      setProximasReservas([])
      setErroDashboard(erro.message)
    }
  }

  // SITUACAO DAS QUADRAS

  async function carregarSituacaoQuadras() {
    try {
      const token = localStorage.getItem('token')

      const resposta = await fetch(`${url}/quadras/dashboard/situacao`, {
        headers: {
          Authorization: `Bearer ${token}`
        }
      })

      if (!resposta.ok) {
        throw new Error('Não foi possível carregar a situação das quadras.')
      }

      const dados = await resposta.json()
      setSituacaoQuadras(dados)

    } catch (erro) {
      setErroDashboard(erro.message)
    }
  }

  // CARREGAMENTO INICIAL

  useEffect(() => {
    carregarQuadrasAtivas()
    carregarReservasHoje()
    carregarReservasPendentes()
    carregarReservasSemana()
    carregarProximasReservas()
    carregarSituacaoQuadras()
  }, [])

  return (
    <div className="dashboard-layout">

      <aside className="menu-lateral">

        <div className="logo">
          <h2>LocaSport</h2>
          <span>GESTÃO DE ARENAS</span>
        </div>

        <nav>
          <a
            className={`menu-item ${paginaAtual === 'dashboard' ? 'ativo' : ''}`}
            onClick={() => setPaginaAtual('dashboard')}
          >
            Dashboard
          </a>

          <button type="button" className={`menu-item ${paginaAtual === 'agenda' ? 'ativo' : ''}`}
            aria-current={paginaAtual === 'agenda' ? 'page' : undefined} onClick={() => setPaginaAtual('agenda')}>
            Agenda
          </button>
          <button type="button" className={`menu-item ${paginaAtual === 'reservas' ? 'ativo' : ''}`}
            aria-current={paginaAtual === 'reservas' ? 'page' : undefined} onClick={() => setPaginaAtual('reservas')}>
            Reservas
          </button>

          <a
            className={`menu-item ${paginaAtual === 'arena' ? 'ativo' : ''}`}
            onClick={() => setPaginaAtual('arena')}
          >
            Minha Arena
          </a>

          <a
            className={`menu-item ${paginaAtual === 'quadras' ? 'ativo' : ''}`}
            onClick={() => setPaginaAtual('quadras')}
          >
            Quadras
          </a>

          {/* MENU DE RELATORIOS */}

          <a
            className={`menu-item ${paginaAtual === 'relatorios' ? 'ativo' : ''}`}
            onClick={() => setPaginaAtual('relatorios')}
          >
            Relatórios
          </a>

          <a
            className={`menu-item ${['configuracoes', 'cadastroAdministrador'].includes(paginaAtual) ? 'ativo' : ''}`}
            onClick={() => setPaginaAtual('configuracoes')}
          >
            Configurações
          </a>
        </nav>

        <div className="perfil-admin">
          <strong>{usuario?.nome}</strong>
          {usuario?.perfil && <span>{usuario.perfil}</span>}
          <button onClick={() => podeSairDaConta() && onSair()}>Sair</button>
        </div>

      </aside>

      <main className="conteudo-dashboard">

        {paginaAtual === 'agenda' ? (
          <AgendaPainel url={url} />

        ) : paginaAtual === 'reservas' ? (
          <ReservasPainel url={url} />

        ) : paginaAtual === 'quadras' ? (
          <Arena acaoInicial="quadras" />

        ) : paginaAtual === 'arena' ? (
          <Arena acaoInicial={acaoArena} />

        ) : paginaAtual === 'relatorios' ? (
          <Relatorios />

        ) : paginaAtual === 'cadastroAdministrador' ? (
          <CadastroAdministrador onVoltar={() => setPaginaAtual('configuracoes')} />

        ) : paginaAtual === 'configuracoes' ? (
          <Configuracoes
            usuario={usuario}
            onUsuarioAtualizado={onUsuarioAtualizado}
            edicaoContaRef={edicaoContaRef}
            onSenhaAlterada={() => onSair('senhaAlterada')}
          />

        ) : (
          <>

            <header className="topo-dashboard">
              <div>
                <h1>Dashboard</h1>
                <p>Visão geral da sua arena</p>
              </div>

              <span>Administrador</span>
            </header>

            {erroDashboard && (
              <p style={{ color: 'red' }}>
                {erroDashboard}
              </p>
            )}

            {/* INDICADORES */}

            <section className="indicadores">

              <div className="card-indicador">
                <span>Reservas hoje</span>
                <h2>{reservasHoje}</h2>
              </div>

              <div className="card-indicador">
                <span>Reservas pendentes</span>
                <h2>{reservasPendentes}</h2>
              </div>

              <div className="card-indicador">
                <span>Quadras ativas</span>
                <h2>{quadrasAtivas}</h2>
              </div>

            </section>

            {/* RESERVAS DA SEMANA */}

            <section className="area-inferior">

              <div className="card-painel">
                <h3>Reservas da semana</h3>

                <div className="grafico-semana">

                  {dadosGraficoSemana.map((item, indice) => (
                    <div className="barra-dia" key={indice}>

                      <span className="quantidade-reservas">
                        {item.quantidade}
                      </span>

                      <div className="coluna-grafico">
                        <div
                          className="barra-grafico"
                          style={{
                            height: `${(item.quantidade / maiorQuantidade) * 100}%`
                          }}
                        />
                      </div>

                      <span className="nome-dia">
                        {item.dia}
                      </span>

                    </div>
                  ))}

                </div>
              </div>

            </section>

            {/* PROXIMAS RESERVAS */}

            <div className="card-painel">
              <h3>Próximas reservas</h3>

              {proximasReservas.length === 0 ? (
                <p>Não há próximas reservas.</p>
              ) : (
                <div className="lista-proximas-reservas">

                  {proximasReservas.slice(0, 5).map(reserva => (
                    <div className="item-reserva" key={reserva.id}>

                      <div>
                        <strong>
                          {reserva.Hora_Inicio?.substring(0, 5)}
                        </strong>

                        <p>
                          {reserva.usuario?.nome || 'Cliente'}
                        </p>
                      </div>

                      <div>
                        <strong>
                          {reserva.quadra?.descricao || 'Quadra'}
                        </strong>

                        <p>
                          {reserva.status?.descricao || 'Sem status'}
                        </p>
                      </div>

                    </div>
                  ))}

                </div>
              )}
            </div>

            {/* SITUACAO DAS QUADRAS */}

            <section className="area-inferior">

              <div className="card-painel">
                <h3>Situação das quadras</h3>

                <div className="situacao-quadras">

                  <div className="indicador-quadra">
                    <span className="indicador-valor">
                      {situacaoQuadras.disponiveis}
                    </span>
                    <span className="indicador-nome">Disponíveis</span>
                  </div>

                  <div className="indicador-quadra">
                    <span className="indicador-valor">
                      {situacaoQuadras.ocupadas}
                    </span>
                    <span className="indicador-nome">Ocupadas</span>
                  </div>

                  <div className="indicador-quadra">
                    <span className="indicador-valor">
                      {situacaoQuadras.bloqueadas}
                    </span>
                    <span className="indicador-nome">Bloqueadas</span>
                  </div>

                </div>
              </div>

            </section>

            {/* ACOES RAPIDAS */}

            <section className="card-painel">
              <h3>Ações rápidas</h3>

              <div className="acoes-rapidas">

                <button
                  className="botao-acao"
                  onClick={() => {
                    setAcaoArena('cadastrar')
                    setPaginaAtual('arena')
                  }}
                >
                  Cadastrar quadra
                </button>

                <button
                  className="botao-acao"
                  onClick={() => {
                    setAcaoArena('horarios')
                    setPaginaAtual('arena')
                  }}
                >
                  Gerenciar quadra
                </button>

                <button
                  className="botao-acao"
                  onClick={() => {
                    setAcaoArena('bloqueios')
                    setPaginaAtual('arena')
                  }}
                >
                  Bloquear horários
                </button>

              </div>
            </section>

          </>
        )}

      </main>

    </div>
  )
}

export default Dashboard
