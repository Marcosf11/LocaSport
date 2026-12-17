import { Confirmacao } from './GestaoUI'

import { lazy, Suspense, useState, useRef } from 'react'
import './Dashboard.css'
import Quadra from './Quadra'
import Relatorios from './Relatorios'
import Configuracoes from './Configuracoes'
import CadastroAdministrador from './CadastroAdministrador'
import ReservasPainel from './ReservasPainel'
import AgendaPainel from './AgendaPainel'
import VisaoGeral from './VisaoGeral'
import DetalhesReserva from './DetalhesReserva'
import NotificacoesAdmin from './NotificacoesAdmin'

const Arena = lazy(() => import('./Arena').catch(() => ({
  default: function FalhaArena() {
    return <p role="alert">Não foi possível abrir Arenas. <button onClick={() => window.location.reload()}>Recarregar página</button></p>
  }
})))

const url = '/backend'

function Dashboard({ usuario, onSair, onUsuarioAtualizado }) {
  const [paginaAtual, definirPagina] = useState('dashboard')
  const [reservaNotificada, setReservaNotificada] = useState(null)
  const edicaoContaRef = useRef({ pendente: false, salvando: false })

  const [confirmarSaida, setConfirmarSaida] = useState(null)

  function aoSairDaConta(acao) {
    const { pendente, salvando } = edicaoContaRef.current
    if (salvando) return
    if (pendente) setConfirmarSaida(() => acao)
    else acao()
  }

  function setPaginaAtual(pagina) {
    if (pagina !== paginaAtual) aoSairDaConta(() => definirPagina(pagina))
  }
  const [versaoArenas, setVersaoArenas] = useState(0)
  const [rotaQuadras, setRotaQuadras] = useState({ arenaId: '', acao: '', versao: 0 })

  function abrirQuadras(arenaId = '', acao = '') {
    aoSairDaConta(() => {
      setRotaQuadras(anterior => ({ arenaId: String(arenaId), acao, versao: anterior.versao + 1 }))
      definirPagina('quadras')
    })
  }
  const [arenaDashboard, setArenaDashboard] = useState('')
  const [rotaReservas, setRotaReservas] = useState({ arena: '', versao: 0 })
  const [cadastroArena, setCadastroArena] = useState(false)

  function abrirReservas(arena = '') {
    aoSairDaConta(() => {
      setRotaReservas(anterior => ({ arena, versao: anterior.versao + 1 }))
      definirPagina('reservas')
    })
  }

  function abrirArenas(cadastrar = false) {
    aoSairDaConta(() => {
      setCadastroArena(cadastrar)
      setVersaoArenas(versao => versao + 1)
      definirPagina('arena')
    })
  }

  return (
    <div className="dashboard-layout">
      {confirmarSaida && <Confirmacao titulo="Descartar alterações?" rotulo="Descartar alterações"
        mensagem="As alterações da conta que ainda não foram salvas serão perdidas."
        cancelar={() => setConfirmarSaida(null)} confirmar={() => {
          setConfirmarSaida(null)
          confirmarSaida()
        }} />}

      <aside className="menu-lateral">

        <div className="logo">
          <h2>LocaSport</h2>
          <span>GESTÃO DE ARENAS</span>
        </div>

        <nav>
          <button type="button"
            className={`menu-item ${paginaAtual === 'dashboard' ? 'ativo' : ''}`}
            aria-current={paginaAtual === 'dashboard' ? 'page' : undefined}
            onClick={() => setPaginaAtual('dashboard')}>
            Dashboard
          </button>

          <button type="button" className={`menu-item ${paginaAtual === 'agenda' ? 'ativo' : ''}`}
            aria-current={paginaAtual === 'agenda' ? 'page' : undefined} onClick={() => setPaginaAtual('agenda')}>
            Agenda
          </button>
          <button type="button" className={`menu-item ${paginaAtual === 'reservas' ? 'ativo' : ''}`}
            aria-current={paginaAtual === 'reservas' ? 'page' : undefined} onClick={() => abrirReservas()}>
            Reservas
          </button>

          <button type="button"
            className={`menu-item ${paginaAtual === 'arena' ? 'ativo' : ''}`} aria-current={paginaAtual === 'arena' ? 'page' : undefined}
            onClick={() => abrirArenas()}
          >
            Minhas arenas
          </button>

          <button type="button"
            className={`menu-item ${paginaAtual === 'quadras' ? 'ativo' : ''}`} aria-current={paginaAtual === 'quadras' ? 'page' : undefined}
            onClick={() => abrirQuadras()}
          >
            Quadras
          </button>

          {/* MENU DE RELATORIOS */}

          <button type="button"
            className={`menu-item ${paginaAtual === 'relatorios' ? 'ativo' : ''}`}
            aria-current={paginaAtual === 'relatorios' ? 'page' : undefined}
            onClick={() => setPaginaAtual('relatorios')}
          >
            Relatórios
          </button>

          <button type="button"
            className={`menu-item ${['configuracoes', 'cadastroAdministrador'].includes(paginaAtual) ? 'ativo' : ''}`}
            aria-current={['configuracoes', 'cadastroAdministrador'].includes(paginaAtual) ? 'page' : undefined}
            onClick={() => setPaginaAtual('configuracoes')}
          >
            Configurações
          </button>
        </nav>

        <div className="perfil-admin">
          <strong>{usuario?.nome}</strong>
          {usuario?.perfil && <span>{usuario.perfil}</span>}
          <button onClick={() => aoSairDaConta(() => onSair())}>Sair</button>
        </div>

      </aside>

      <main className="conteudo-dashboard">
        <div className="notificacoes-barra">
          <NotificacoesAdmin url={url} abrirReserva={setReservaNotificada} />
        </div>
        {reservaNotificada != null && <DetalhesReserva key={reservaNotificada} url={url} id={reservaNotificada}
          fechar={() => setReservaNotificada(null)} variante="gestao" />}

        {paginaAtual === 'agenda' ? (
          <AgendaPainel url={url} />

        ) : paginaAtual === 'reservas' ? (
          <ReservasPainel key={rotaReservas.versao} url={url} arenaInicial={rotaReservas.arena} />

        ) : paginaAtual === 'quadras' ? (
          <Quadra key={rotaQuadras.versao} arenaInicial={rotaQuadras.arenaId} acaoInicial={rotaQuadras.acao} />

        ) : paginaAtual === 'arena' ? (
          <Suspense fallback={<p role="status">Carregando arenas…</p>}>
            <Arena key={versaoArenas} abrirQuadras={abrirQuadras} cadastroInicial={cadastroArena} />
          </Suspense>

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
          <VisaoGeral url={url} usuario={usuario} arenaId={arenaDashboard} setArenaId={setArenaDashboard}
            abrirReservas={abrirReservas} abrirAgenda={() => setPaginaAtual('agenda')}
            cadastrarArena={() => abrirArenas(true)} cadastrarQuadra={id => abrirQuadras(id, 'cadastrar')}
            gerenciarQuadra={id => abrirQuadras(id, 'horarios')} bloquearHorarios={id => abrirQuadras(id, 'bloqueios')}
            abrirRelatorios={() => setPaginaAtual('relatorios')} />
        )}

      </main>

    </div>
  )
}

export default Dashboard
