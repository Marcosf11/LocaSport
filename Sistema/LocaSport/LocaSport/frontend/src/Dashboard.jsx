import { Confirmacao, Estados } from './GestaoUI'

import { lazy, Suspense, useEffect, useState, useRef } from 'react'
import './Dashboard.css'
import Quadra from './Quadra'
import Relatorios from './Relatorios'
import Configuracoes from './Configuracoes'
import { ehSuperAdmin } from './auth'
import { Administradores, ResumoGlobal, Pagamentos, Responsaveis } from './SuperAdmin'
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
  const [compacto, setCompacto] = useState(null)
  const [tablet, setTablet] = useState(false)
  const [movel, setMovel] = useState(false)
  const [aberto, setAberto] = useState(false)
  useEffect(() => {
    const media = window.matchMedia('(max-width: 700px)')
    const estreita = window.matchMedia('(max-width: 1000px)')
    const atualizar = () => {
      setMovel(media.matches)
      setTablet(estreita.matches)
    }
    atualizar()
    media.addEventListener('change', atualizar)
    estreita.addEventListener('change', atualizar)
    return () => {
      media.removeEventListener('change', atualizar)
      estreita.removeEventListener('change', atualizar)
    }
  }, [])
  const recolhido = movel ? !aberto : (compacto ?? tablet)
  const global = ehSuperAdmin(usuario)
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

  const itens = [
    ['dashboard', global ? 'Dashboard geral' : 'Dashboard', 'M3 3h7v7H3z M14 3h7v7h-7z M3 14h7v7H3z M14 14h7v7h-7z'],
    ...(global ? [
      ['administradores', 'Administradores', 'M16 21v-2a6 6 0 0 0-12 0v2 M14 7a4 4 0 1 1-8 0 4 4 0 1 1 8 0 M19 6v6 M16 9h6'],
      ['responsaveis', 'Vínculos e suspensões', 'M10 13a5 5 0 0 0 7 0l3-3a5 5 0 0 0-7-7l-2 2 M14 11a5 5 0 0 0-7 0l-3 3a5 5 0 0 0 7 7l2-2'],
      ['pagamentos', 'Pagamentos', 'M2 5h20v14H2z M2 10h20 M6 15h4']
    ] : []),
    ['agenda', 'Agenda', 'M3 5h18v16H3z M3 10h18 M8 3v4 M16 3v4'],
    ['reservas', 'Reservas', 'M6 4h12v17l-6-4-6 4z M9 10l2 2 4-4'],
    ['arena', global ? 'Arenas' : 'Minhas arenas', 'M3 21V9l9-6 9 6v12H3z M8 21v-8h8v8 M3 10h18'],
    ['quadras', 'Quadras', 'M2 5h20v14H2z M12 5v14 M2 9h4v6H2 M22 9h-4v6h4'],
    ['relatorios', 'Relatórios', 'M3 3v18h18 M8 16V9 M13 16V5 M18 16v-5'],
    ['configuracoes', 'Configurações', 'M3 7h5m4 0h9M3 17h9m4 0h5 M8 5h4v4H8z M12 15h4v4h-4z']
  ]

  return (
    <div className="dashboard-layout" data-recolhido={recolhido}>
      {confirmarSaida && <Confirmacao titulo="Descartar alterações?" rotulo="Descartar alterações"
        mensagem="As alterações da conta que ainda não foram salvas serão perdidas."
        cancelar={() => setConfirmarSaida(null)} confirmar={() => {
          setConfirmarSaida(null)
          confirmarSaida()
        }} />}

      <aside className="menu-lateral">

        <div className="logo">
          <h2>LocaSport</h2>
          <span>{global ? 'SUPER ADMIN' : 'GESTÃO DE ARENAS'}</span>
        </div>

        <button className="menu-alternar" type="button" aria-controls="menu-admin"
          aria-expanded={!recolhido} aria-label={recolhido ? 'Expandir menu' : 'Recolher menu'}
          onClick={() => movel ? setAberto(!aberto) : setCompacto(!recolhido)}>
          <svg width="22" height="22" viewBox="0 0 24 24" aria-hidden="true" stroke="currentColor" strokeWidth="2">
            <path d={movel && aberto ? 'M5 5l14 14M19 5 5 19' : 'M3 6h18M3 12h18M3 18h18'} />
          </svg>
        </button>
        <nav id="menu-admin" aria-label="Navegação administrativa">
          {itens.map(([id, nome, desenho]) => <button key={id} type="button"
            title={nome} aria-label={nome} className={'menu-item' + (paginaAtual === id ? ' ativo' : '')}
            aria-current={paginaAtual === id ? 'page' : undefined}
            onClick={() => {
              if (movel) setAberto(false)
              if (id === 'reservas') abrirReservas()
              else if (id === 'arena') abrirArenas()
              else if (id === 'quadras') abrirQuadras()
              else setPaginaAtual(id)
            }}>
            <svg aria-hidden="true" width="20" height="20" viewBox="0 0 24 24" fill="none"
              stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round">
              <path d={desenho} />
            </svg>
            <span>{nome}</span>
          </button>)}
        </nav>

        <div className="perfil-admin">
          <strong>{usuario?.nome}</strong>
          {usuario?.perfil && <span>{usuario.perfil}</span>}
          <button onClick={() => aoSairDaConta(() => onSair())}>Sair</button>
        </div>

      </aside>

      <main className="conteudo-dashboard" data-pagina={paginaAtual}>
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
          <Suspense fallback={<Estados carregando />}>
            <Arena global={global} key={versaoArenas} abrirQuadras={abrirQuadras} cadastroInicial={cadastroArena} />
          </Suspense>

        ) : paginaAtual === 'relatorios' ? (
          <Relatorios global={global} />

        ) : global && paginaAtual === 'administradores' ? (
          <Administradores vincular={() => setPaginaAtual('responsaveis')} />
        ) : global && paginaAtual === 'responsaveis' ? (
          <Responsaveis />
        ) : global && paginaAtual === 'pagamentos' ? (
          <Pagamentos />

        ) : paginaAtual === 'configuracoes' ? (
          <Configuracoes
            usuario={usuario}
            onUsuarioAtualizado={onUsuarioAtualizado}
            edicaoContaRef={edicaoContaRef}
            onSenhaAlterada={() => onSair('senhaAlterada')}
          />

        ) : (
          <>
          {global && <ResumoGlobal />}
          <VisaoGeral global={global} url={url} usuario={usuario} arenaId={arenaDashboard} setArenaId={setArenaDashboard}
            abrirReservas={abrirReservas} abrirAgenda={() => setPaginaAtual('agenda')}
            cadastrarArena={() => abrirArenas(true)} cadastrarQuadra={id => abrirQuadras(id, 'cadastrar')}
            gerenciarQuadra={id => abrirQuadras(id, 'horarios')} bloquearHorarios={id => abrirQuadras(id, 'bloqueios')}
            abrirRelatorios={() => setPaginaAtual('relatorios')} />
          </>
        )}

      </main>

    </div>
  )
}

export default Dashboard
