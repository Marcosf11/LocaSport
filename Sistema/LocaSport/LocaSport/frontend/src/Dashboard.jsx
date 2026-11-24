
import { useState, useEffect } from 'react'
import './Dashboard.css'
import Arena from './Arena'

function Dashboard({ usuario, onSair }) {
  const [paginaAtual, setPaginaAtual] = useState('dashboard')
  const [reservasHoje, setReservasHoje] = useState('--')
  const [quadrasAtivas, setQuadrasAtivas] = useState('--')
  const [erroDashboard, setErroDashboard] = useState('')
  const [reservasPendentes, setReservasPendentes] = useState('--')
  const [reservasSemana, setReservasSemana] = useState([])
  const [proximasReservas, setProximasReservas] = useState([])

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

    const [situacaoQuadras, setSituacaoQuadras] = useState({
      disponiveis: 0,
      ocupadas: 0,
      bloqueadas: 0
    })

    return {
      dia,
      quantidade: registro ? Number(registro[1]) : 0
    }
  })

  const maiorQuantidade = Math.max(
    ...dadosGraficoSemana.map(item => item.quantidade),
    1
  )

  const url = 'https://locasport-api-b8c2gagrd8hqhmc9.southafricanorth-01.azurewebsites.net'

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
      setErroDashboard('')

    } catch (erro) {
      setErroDashboard(erro.message)
      setQuadrasAtivas('--')
    }
  }

  useEffect(() => {
    carregarQuadrasAtivas()
    carregarReservasHoje()
    carregarReservasPendentes()
    carregarReservasSemana()
    carregarProximasReservas()
    carregarSituacaoQuadras()
  }, [])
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
  }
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

          <a className="menu-item">Agenda</a>
          <a className="menu-item">Reservas</a>

          <a
            className={`menu-item ${paginaAtual === 'arena' ? 'ativo' : ''}`}
            onClick={() => setPaginaAtual('arena')}
          >
            Minha Arena
          </a>

          <a className="menu-item">Quadras</a>
          <a className="menu-item">Preços e horários</a>
          <a className="menu-item">Clientes</a>
          <a className="menu-item">Relatórios</a>
          <a className="menu-item">Configurações</a>
        </nav>

        <div className="perfil-admin">
          <strong>{usuario?.nome || 'Administrador'}</strong>
          <span>Minha Arena</span>
          <button onClick={onSair}>Sair</button>
        </div>

      </aside>

      <main className="conteudo-dashboard">

        {paginaAtual === 'arena' ? (
          <Arena />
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

              <div className="card-indicador">
                <span>Clientes cadastrados</span>
                <h2>--</h2>
              </div>

            </section>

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
                          {reserva.quadra?.nome || 'Quadra'}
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

              <div className="card-painel">
                <h3>Atividades recentes</h3>
                <p>
                  As últimas movimentações da arena
                  aparecerão neste espaço.
                </p>
              </div>

            </section>

            <section className="card-painel">
              <h3>Ações rápidas</h3>
              <p>
                Atalhos para cadastro de quadras,
                gerenciamento de horários e bloqueios.
              </p>
            </section>

          </>
        )}

      </main>

    </div >
  )
}

export default Dashboard
