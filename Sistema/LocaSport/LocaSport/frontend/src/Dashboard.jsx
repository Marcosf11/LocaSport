
import { useState, useEffect } from 'react'
import './Dashboard.css'
import Arena from './Arena'

function Dashboard() {
  const [paginaAtual, setPaginaAtual] = useState('dashboard')
  const [reservasHoje, setReservasHoje] = useState('--')
  const [quadrasAtivas, setQuadrasAtivas] = useState('--')
  const [erroDashboard, setErroDashboard] = useState('')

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
          <strong>Administrador</strong>
          <span>Minha Arena</span>
          <button>Sair</button>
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
                <h2>--</h2>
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
                <p>
                  O gráfico com a quantidade de reservas
                  por dia será integrado ao backend.
                </p>
              </div>

              <div className="card-painel">
                <h3>Próximas reservas</h3>
                <p>
                  Aqui serão exibidos os horários,
                  clientes, quadras e status das próximas reservas.
                </p>
              </div>

            </section>

            <section className="area-inferior">

              <div className="card-painel">
                <h3>Situação das quadras</h3>
                <p>
                  Aqui será possível acompanhar as quadras
                  disponíveis, ocupadas e bloqueadas.
                </p>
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

    </div>
  )
}

export default Dashboard
