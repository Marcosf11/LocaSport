
import { useState } from 'react'
import './Dashboard.css'
import Arena from './Arena'

function Dashboard() {
  const [paginaAtual, setPaginaAtual] = useState('dashboard')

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

            <section className="indicadores">
              <div className="card-indicador">
                <span>Reservas hoje</span>
                <h2>--</h2>
              </div>

              <div className="card-indicador">
                <span>Ocupação do dia</span>
                <h2>--</h2>
              </div>

              <div className="card-indicador">
                <span>Quadras ativas</span>
                <h2>--</h2>
              </div>

              <div className="card-indicador">
                <span>Reservas pendentes</span>
                <h2>--</h2>
              </div>
            </section>

            <section className="area-inferior">
              <div className="card-painel">
                <h3>Ocupação da Arena</h3>
                <p>Gráfico de ocupação será integrado posteriormente.</p>
              </div>

              <div className="card-painel">
                <h3>Próximas Reservas</h3>
                <p>As próximas reservas aparecerão aqui.</p>
              </div>
            </section>

            <section className="area-inferior">
              <div className="card-painel">
                <h3>Ações rápidas</h3>
                <p>Atalhos para as principais funções da arena.</p>
              </div>

              <div className="card-painel">
                <h3>Atividade recente</h3>
                <p>As atividades recentes aparecerão aqui.</p>
              </div>
            </section>
          </>
        )}

      </main>
    </div>
  )
}

export default Dashboard
