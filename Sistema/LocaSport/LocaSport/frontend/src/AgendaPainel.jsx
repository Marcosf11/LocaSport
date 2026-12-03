import { useCallback, useMemo, useState } from 'react'
import { Aviso, Botao, Campo, Dialogo, Estados } from './GestaoUI'
import DetalhesReserva from './DetalhesReserva'
import AgendaGrade from './AgendaGrade'
import {
  consultarEscopoAgenda, estadosAgenda, horaAgenda,
  identificarReservaAgenda, moverData, prepararEventos, rotuloData, segundaDaSemana, useAgendaSemanal
} from './agendaDados'
import { agoraLocal, normalizar, useConsultaAdministrativa, useRelogioReservas } from './reservasAdministrativo'
import './AgendaPainel.css'

const modos = { quadras: 'Por quadras', semana: 'Semana', dia: 'Dia' }
const dataLonga = { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' }
const semQuadras = []

function SeletorDeData({ dia, selecionar }) {
  return <Campo rotulo="Ir para a data">
    <input type="date" value={dia} max="9999-12-24" min="0001-01-08" onChange={evento => {
      if (evento.target.value && evento.target.validity.valid) selecionar(evento.target.value)
    }} />
  </Campo>
}

function ModalEvento({ url, selecao, fechar, abrirDetalhes }) {
  const { evento, coluna } = selecao
  const consulta = useCallback(signal => evento.reservaId != null ? Promise.resolve(evento.reservaId) : evento.tipo === 'reservado'
    ? identificarReservaAgenda(url, evento, coluna, signal) : Promise.resolve(null), [url, evento, coluna])
  const identificacao = useConsultaAdministrativa(coluna.chave, consulta)
  const reservado = evento.tipo === 'reservado'

  return <Dialogo titulo={reservado ? 'Horário reservado' : 'Horário bloqueado'} cancelar={fechar}>
    <dl className="agenda-detalhes">
      {reservado && <div><dt>Reserva</dt><dd>{identificacao.carregando ? 'Identificando…' :
        identificacao.dados == null ? 'Número indisponível' : '#' + identificacao.dados}</dd></div>}
      <div><dt>Quadra</dt><dd>{coluna.quadra.nome}</dd></div>
      <div><dt>Arena</dt><dd>{coluna.quadra.arena}</dd></div>
      <div><dt>Data</dt><dd>{rotuloData(coluna.dia)}</dd></div>
      <div><dt>Horário</dt><dd>{horaAgenda(evento.inicio)}–{horaAgenda(evento.fim)}</dd></div>
      <div><dt>Status</dt><dd>{evento.status || estadosAgenda[evento.tipo]}</dd></div>
      <div><dt>{reservado ? 'Cliente' : 'Motivo'}</dt><dd>{evento.descricao || 'Não informado'}</dd></div>
    </dl>
    {identificacao.erro && <Aviso erro>Não foi possível consultar o número da reserva.</Aviso>}
    <div className="gestao-acoes">
      <Botao variante="secundario" autoFocus onClick={fechar}>Fechar</Botao>
      {identificacao.erro && <Botao variante="secundario" onClick={identificacao.recarregar}>Tentar novamente</Botao>}
      {identificacao.dados != null && <Botao onClick={() => abrirDetalhes(identificacao.dados)}>Ver detalhes</Botao>}
    </div>
  </Dialogo>
}

export default function AgendaPainel({ url }) {
  const hoje = useRelogioReservas().slice(0, 10)
  const [dia, setDia] = useState(() => agoraLocal().slice(0, 10))
  const [arena, setArena] = useState('')
  const [quadra, setQuadra] = useState('')
  const [modo, setModo] = useState('quadras')
  const [evento, setEvento] = useState(null)
  const [verCanceladas, setVerCanceladas] = useState(false)
  const [detalhes, setDetalhes] = useState(null)
  const inicio = segundaDaSemana(dia)
  const final = moverData(inicio, 6)
  const consultarEscopo = useCallback(signal => consultarEscopoAgenda(url, signal), [url])
  const escopo = useConsultaAdministrativa(url, consultarEscopo)
  const opcoes = escopo.dados?.quadras ?? semQuadras

  const quadrasFiltradas = useMemo(() => opcoes.filter(item => !arena || item.arenaId === arena), [opcoes, arena])
  const selecionadas = useMemo(() => quadrasFiltradas.filter(item => !quadra || item.id === quadra), [quadrasFiltradas, quadra])
  const ids = selecionadas.map(item => item.id).join(',')
  const agenda = useAgendaSemanal(url, inicio, ids)

  const colunas = []
  if (agenda.dados && agenda.dados.length === selecionadas.length) {
    selecionadas.forEach((item, indice) => {
      for (const dadosDia of agenda.dados[indice].dias) {
        if (modo !== 'semana' && dadosDia.data !== dia) continue
        colunas.push({
          chave: item.id + ':' + dadosDia.data, quadra: item, dia: dadosDia.data,
          interditada: normalizar(item.status) === 'interditada',
          eventos: prepararEventos(dadosDia.eventos.filter(item => item.tipo !== 'cancelado')),
          canceladas: dadosDia.eventos.filter(item => item.tipo === 'cancelado')
        })
      }
    })
  }

  function selecionarArena(id) {
    setArena(id)
    if (quadra && id && !opcoes.some(item => item.id === quadra && item.arenaId === id)) {
      setQuadra('')
      setModo('quadras')
    }
  }

  const canceladas = colunas.flatMap(coluna => coluna.canceladas.map(item => ({ item, coluna })))
  const periodo = modo === 'semana'
    ? rotuloData(inicio) + ' a ' + rotuloData(final)
    : rotuloData(dia, dataLonga)
  const carregando = escopo.carregando || (selecionadas.length > 0 && agenda.carregando)
  const erro = escopo.erro || agenda.erro
  const quadraSelecionada = quadrasFiltradas.find(item => item.id === quadra)

  return <section className="agenda-painel gestao">
    {evento && <ModalEvento url={url} selecao={evento} fechar={() => setEvento(null)} abrirDetalhes={id => {
      setEvento(null)
      setDetalhes(id)
    }} />}
    {detalhes != null && <DetalhesReserva key={detalhes} url={url} id={detalhes} fechar={() => setDetalhes(null)} variante="gestao" />}
    <header className="agenda-topo">
      <div><h1>Agenda</h1><p>Acompanhe os horários, reservas e bloqueios das suas quadras.</p></div>
      <div className="gestao-filtros agenda-filtros">
        <Campo rotulo="Arena"><select value={arena} onChange={e => selecionarArena(e.target.value)} disabled={!escopo.dados}>
          <option value="">Todas as arenas</option>
          {escopo.dados?.arenas.map(item => <option key={item.id} value={item.id}>{item.nome}</option>)}
        </select></Campo>
        <Campo rotulo="Quadra"><select value={quadra} disabled={!escopo.dados || !quadrasFiltradas.length} onChange={e => {
          setQuadra(e.target.value)
          setModo(e.target.value ? 'semana' : 'quadras')
        }}>
          <option value="">Todas as quadras</option>
          {quadrasFiltradas.map(item => <option key={item.id} value={item.id}>
            {arena ? item.nome : item.nome + ' · ' + item.arena}
          </option>)}
        </select></Campo>
      </div>
    </header>

    <div className="agenda-calendario">
      <header className="agenda-toolbar">
        <div className="agenda-navegacao">
          <Botao variante="secundario" aria-label={modo === 'semana' ? 'Semana anterior' : 'Dia anterior'}
            onClick={() => setDia(moverData(dia, modo === 'semana' ? -7 : -1))}>‹</Botao>
          <Botao variante="secundario" onClick={() => setDia(hoje)}>Hoje</Botao>
          <Botao variante="secundario" aria-label={modo === 'semana' ? 'Próxima semana' : 'Próximo dia'}
            onClick={() => setDia(moverData(dia, modo === 'semana' ? 7 : 1))}>›</Botao>
          <h2 aria-live="polite">{periodo}</h2>
        </div>
        <div className="agenda-controles">
          <SeletorDeData dia={dia} selecionar={setDia} />
          <div className="agenda-modos" role="group" aria-label="Visualização">
            {Object.entries(modos).map(([id, rotulo]) => <Botao key={id} variante="secundario"
              disabled={!quadra && id !== 'quadras'} aria-pressed={modo === id}
              title={!quadra && id !== 'quadras' ? 'Selecione uma quadra para usar este modo.' : undefined}
              onClick={() => setModo(id)}>{rotulo}</Botao>)}
          </div>
        </div>
      </header>
      <div className="agenda-contexto">
        {modo !== 'quadras' && quadraSelecionada && <p>{quadraSelecionada.nome} <span>· {quadraSelecionada.arena}</span></p>}
        <Botao variante="secundario" aria-expanded={verCanceladas} aria-controls="agenda-canceladas"
          onClick={() => setVerCanceladas(valor => !valor)}>Cancelamentos</Botao>
        <ul className="agenda-legenda" aria-label="Legenda">{Object.entries(estadosAgenda).map(([chave, rotulo]) =>
          <li key={chave}><span className={'agenda-amostra agenda-' + chave} aria-hidden="true" />{rotulo}</li>)}</ul>
      </div>
      <section id="agenda-canceladas" className="agenda-canceladas" hidden={!verCanceladas}>
        {!canceladas.length ? <p>Nenhum cancelamento no período e nos filtros selecionados.</p> :
          <ul>{canceladas.map(({ item, coluna }) => <li key={item.reservaId}>
            <button type="button" onClick={() => setDetalhes(item.reservaId)}>
              <span className="agenda-cancelada-status">Cancelada</span> {item.descricao || 'Cliente'} · {coluna.quadra.nome}
              {' · '}{rotuloData(coluna.dia)} · {horaAgenda(item.inicio)}–{horaAgenda(item.fim)}
            </button>
          </li>)}</ul>}
      </section>
      <div className="agenda-conteudo">
        {erro ? <div className="agenda-retorno"><Aviso erro>{erro}</Aviso>
          <Botao variante="secundario" onClick={escopo.erro ? escopo.recarregar : agenda.recarregar}>Tentar novamente</Botao>
        </div> : <Estados carregando={carregando}
          vazio={!selecionadas.length && 'Nenhuma quadra vinculada aos filtros selecionados.'}>
          <AgendaGrade colunas={colunas} modo={modo} hoje={hoje} abrirEvento={setEvento} />
        </Estados>}
      </div>
    </div>
  </section>
}
