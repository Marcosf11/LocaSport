import { requisicaoApi } from './auth'
import { useCallback, useEffect, useRef, useState } from 'react'
import { Aviso, Botao, Dialogo, Estados } from './GestaoUI'
import { consultarReserva } from './dadosReserva'
import { useConsultaAdministrativa } from './reservasAdministrativo'
import './NotificacoesAdmin.css'

const caminho = '/api/admin/notificacoes'
const dataHora = new Intl.DateTimeFormat('pt-BR', {
  dateStyle: 'short', timeStyle: 'short', timeZone: 'America/Sao_Paulo'
})

function Lista({ resultado, selecionar, marcar, salvando }) {
  return <>
    {resultado.erro && <Aviso erro>{resultado.erro} <Botao variante="secundario" onClick={resultado.recarregar}>Tentar novamente</Botao></Aviso>}
    <Estados carregando={resultado.carregando}
      vazio={resultado.dados?.itens.length === 0 && 'Você ainda não tem notificações.'}>
      <ul className="notificacoes-lista">
        {resultado.dados?.itens.map(item => <li key={item.id} className={Number(item.lida) ? '' : 'notificacao-nao-lida'}>
          <button type="button" className="notificacao-abrir" onClick={() => selecionar(item)}>
            <strong>{item.titulo}</strong>
            <span>{item.mensagem}</span>
            <time dateTime={item.dataCriacao}>{dataHora.format(new Date(item.dataCriacao))}</time>
            {!Number(item.lida) && <span className="notificacao-indicacao">Não lida</span>}
          </button>
          {!Number(item.lida) && <button type="button" className="notificacao-marcar" disabled={salvando}
            aria-label={'Marcar como lida: ' + item.titulo} onClick={() => marcar(item.id)}>✓</button>}
        </li>)}
      </ul>
    </Estados>
  </>
}

export default function NotificacoesAdmin({ url, abrirReserva }) {
  const [aberto, setAberto] = useState(false)
  const [historico, setHistorico] = useState(false)
  const [cursores, setCursores] = useState([])
  const [salvando, setSalvando] = useState(false)
  const [erro, setErro] = useState('')
  const raiz = useRef(null)
  const sino = useRef(null)
  const requisicao = useRef(null)

  const antes = cursores.at(-1)
  const consultarRecentes = useCallback(signal => consultarReserva(url, caminho, signal), [url])
  const recentes = useConsultaAdministrativa(url, consultarRecentes, 30000)
  const consultarPagina = useCallback(signal => antes == null ? Promise.resolve(null)
    : consultarReserva(url, caminho + '?' + new URLSearchParams({ antes }), signal), [url, antes])
  const pagina = useConsultaAdministrativa(JSON.stringify([url, antes]), consultarPagina, antes == null ? 0 : 30000)
  const resultado = antes == null ? recentes : pagina
  const naoLidas = recentes.dados?.naoLidas ?? 0

  useEffect(() => () => requisicao.current?.abort(), [])
  useEffect(() => {
    if (!aberto) return
    const fecharFora = evento => {
      if (!raiz.current?.contains(evento.target)) setAberto(false)
    }
    const teclado = evento => {
      if (evento.key === 'Escape') {
        setAberto(false)
        sino.current?.focus()
      }
    }
    document.addEventListener('pointerdown', fecharFora)
    document.addEventListener('keydown', teclado)
    return () => {
      document.removeEventListener('pointerdown', fecharFora)
      document.removeEventListener('keydown', teclado)
    }
  }, [aberto])

  async function marcar(id) {
    if (requisicao.current) return
    const controle = new AbortController()
    requisicao.current = controle
    setSalvando(true)
    setErro('')
    try {
      const resposta = await requisicaoApi(url + caminho + (id == null ? '/lidas' : '/' + id + '/lida'), {
        method: 'PUT', signal: controle.signal
      })
      if (!resposta.ok) throw new Error('Não foi possível marcar as notificações como lidas.')
      if (!controle.signal.aborted) {
        recentes.recarregar()
        if (antes != null) pagina.recarregar()
      }
    } catch (falha) {
      if (!controle.signal.aborted) setErro(falha.message)
    } finally {
      requisicao.current = null
      if (!controle.signal.aborted) setSalvando(false)
    }
  }

  function fecharHistorico() {
    setHistorico(false)
    setCursores([])
    sino.current?.focus()
  }

  function selecionar(item) {
    if (!Number(item.lida)) marcar(item.id)
    setAberto(false)
    if (historico) fecharHistorico()
    abrirReserva(item.reservaId)
  }

  const marcarTodas = <Botao variante="secundario" disabled={salvando || naoLidas === 0}
    onClick={() => marcar()}>Marcar todas como lidas</Botao>

  return <div ref={raiz} className="notificacoes-admin gestao">
    <button ref={sino} type="button" className="notificacoes-sino" aria-expanded={aberto} aria-controls={aberto ? "notificacoes-recentes" : undefined}
      aria-label={naoLidas ? 'Notificações, ' + naoLidas + ' não lidas' : 'Notificações'}
      onClick={() => setAberto(valor => !valor)}>
      <svg viewBox="0 0 24 24" width="22" height="22" aria-hidden="true" fill="none" stroke="currentColor" strokeWidth="1.7">
        <path d="M18 8a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9m-8 12a2 2 0 0 0 4 0" />
      </svg>
      {naoLidas > 0 && <span aria-hidden="true">{naoLidas > 99 ? '99+' : naoLidas}</span>}
    </button>
    {aberto && <section id="notificacoes-recentes" className="notificacoes-painel" aria-label="Notificações recentes">
      <header>
        <div>
          <h2>Notificações</h2>
          {recentes.dados && <small>{naoLidas === 1 ? '1 não lida' : naoLidas + ' não lidas'}</small>}
        </div>
        {marcarTodas}
      </header>
      <Aviso erro>{erro}</Aviso>
      <Lista resultado={recentes} selecionar={selecionar} marcar={marcar} salvando={salvando} />
      <footer><Botao variante="secundario" onClick={() => {
        setAberto(false)
        setHistorico(true)
      }}>Ver histórico</Botao></footer>
    </section>}
    {historico && <Dialogo titulo="Histórico de notificações" cancelar={fecharHistorico}>
      <div className="notificacoes-historico">
        <div className="gestao-acoes">
          <Botao variante="secundario" autoFocus onClick={fecharHistorico}>Fechar</Botao>
          {marcarTodas}
        </div>
        <Aviso erro>{erro}</Aviso>
        <Lista {...{ resultado, selecionar, marcar, salvando }} />
        <footer>
          <Botao variante="secundario" disabled={!cursores.length || resultado.carregando}
            onClick={() => setCursores(atual => atual.slice(0, -1))}>Anterior</Botao>
          <Botao variante="secundario" disabled={!resultado.dados?.mais || resultado.carregando}
            onClick={() => setCursores(atual => [...atual, resultado.dados.itens.at(-1).id])}>Próxima</Botao>
        </footer>
      </div>
    </Dialogo>}
  </div>
}
