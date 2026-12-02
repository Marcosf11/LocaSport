import { useCallback, useState } from 'react'
import { Aviso, Botao, Campo, Estados } from './GestaoUI'
import DetalhesReserva from './DetalhesReserva'
import { consultarReserva, horaReserva } from './dadosReserva'
import { consultarQuadrasArena } from './quadrasArena'
import {
  apresentarReserva, compararReservas, consultarRelatorioReservas, normalizar,
  useConsultaAdministrativa, useRelogioReservas
} from './reservasAdministrativo'

const diasDaSemana = ['Seg', 'Ter', 'Qua', 'Qui', 'Sex', 'Sáb', 'Dom']
const secoes = ['Ativas', 'Inativas', 'Interditadas']
const inteiro = new Intl.NumberFormat('pt-BR')
const semArenas = []

function somarDias(dia, quantidade) {
  const data = new Date(dia + 'T00:00:00Z')
  data.setUTCDate(data.getUTCDate() + quantidade)
  return data.toISOString().slice(0, 10)
}

function semanaDe(hoje) {
  const semana = new Date(hoje + 'T00:00:00Z').getUTCDay()
  return somarDias(hoje, -((semana + 6) % 7))
}

const dataLonga = new Intl.DateTimeFormat('pt-BR', { timeZone: 'UTC', weekday: 'long', day: 'numeric', month: 'long' })
const mesCurto = new Intl.DateTimeFormat('pt-BR', { timeZone: 'UTC', month: 'short' })
const dataCurta = new Intl.DateTimeFormat('pt-BR', { timeZone: 'UTC', day: '2-digit', month: 'short' })
const dataCompleta = new Intl.DateTimeFormat('pt-BR', { timeZone: 'UTC', dateStyle: 'long' })
const dataCalendario = dia => new Date(dia + 'T12:00:00Z')
const caminhos = {
  agenda: 'M8 3v4m8-4v4M4 10h16M6 5h12a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2Z',
  relogio: 'M12 8v4l3 2m6-2a9 9 0 1 1-18 0 9 9 0 0 1 18 0Z',
  quadra: 'M3 5h18v14H3zM12 5v14m3-7a3 3 0 1 1-6 0 3 3 0 0 1 6 0Z',
  seta: 'm9 6 6 6-6 6',
  mais: 'M12 5v14M5 12h14',
  lista: 'M8 6h12M8 12h12M8 18h12M4 6h.01M4 12h.01M4 18h.01',
  bloquear: 'M8 10V7a4 4 0 1 1 8 0v3M6 10h12v10H6z',
  relatorio: 'M4 19h16M7 15v-4m5 4V5m5 10V8'
}

function Icone({ nome }) {
  return <svg className="visao-icone" viewBox="0 0 24 24" width="17" height="17" aria-hidden="true">
    <path d={caminhos[nome]} fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" strokeLinejoin="round" />
  </svg>
}

function Indicador({ titulo, valor, consulta, descricao, icone }) {
  const ajuda = consulta.carregando ? 'Carregando' : consulta.erro ? 'Consulta indisponível' : descricao
  return <article className="visao-card visao-indicador" title={ajuda} aria-description={ajuda}>
    <h2>{titulo}</h2>
    <Icone nome={icone} />
    <strong aria-label={consulta.carregando || consulta.erro ? ajuda : undefined}>
      {consulta.carregando ? '…' : consulta.erro || valor == null ? '—' : inteiro.format(valor)}
    </strong>
  </article>
}

function GraficoSemanal({ dias }) {
  const passo = Math.max(1, Math.ceil(Math.max(...dias.map(dia => dia.total)) / 4))
  const escala = passo * 4
  return <div className="visao-grafico" role="img"
    aria-label={dias.map(({ data, total }) => dataCompleta.format(dataCalendario(data)) + ': ' + total).join('; ')}>
    <div className="visao-eixo" aria-hidden="true">
      {[4, 3, 2, 1, 0].map(nivel => <span key={nivel}>{inteiro.format(nivel * passo)}</span>)}
    </div>
    <svg className="visao-plotagem" viewBox="0 0 420 100" preserveAspectRatio="none" aria-hidden="true">
      {[0, 25, 50, 75, 100].map(y =>
        <line key={y} x1="0" x2="420" y1={y} y2={y} className="visao-linha-grade" />)}
      {dias.map(({ data, total }, i) => {
        const altura = total * 100 / escala
        return <g key={data}>
          <title>{dataCompleta.format(dataCalendario(data))} · {total} {total === 1 ? 'reserva' : 'reservas'}</title>
          <rect x={i * 60} y="0" width="60" height="100" fill="transparent" />
          {total > 0 && <rect x={i * 60 + 17} y={100 - altura} width="26" height={altura}
            rx="3" ry="2" className="visao-barra" />}
        </g>
      })}
    </svg>
    <div className="visao-dias" aria-hidden="true">{diasDaSemana.map(dia => <span key={dia}>{dia}</span>)}</div>
  </div>
}

function RoscaQuadras({ total, porStatus, outros }) {
  const categorias = [...secoes.map((nome, indice) => ({
    nome, quantidade: porStatus[nome], classe: ['ativa', 'inativa', 'interditada'][indice]
  })), ...(outros > 0 ? [{ nome: 'Outros status', quantidade: outros, classe: 'outros' }] : [])]
  return <div className="visao-situacao">
    <div className="visao-rosca" role="img" aria-label={inteiro.format(total) + ' quadras no total'}>
      <svg viewBox="0 0 100 100" aria-hidden="true">
        <circle className="visao-rosca-trilho" cx="50" cy="50" r="40" />
        {categorias.map(({ nome, quantidade, classe }, i) => {
          if (!total || !quantidade) return null
          const anteriores = categorias.slice(0, i).reduce((soma, item) => soma + item.quantidade, 0)
          const proporcao = quantidade * 100 / total
          return <circle key={nome} className={'visao-segmento ' + classe} cx="50" cy="50" r="40" pathLength="100"
            strokeDasharray={proporcao + ' ' + (100 - proporcao)}
            strokeDashoffset={-anteriores * 100 / total} transform="rotate(-90 50 50)" />
        })}
      </svg>
      <div className="visao-rosca-total" aria-hidden="true"><strong>{inteiro.format(total)}</strong><span>Quadras</span></div>
    </div>
    <div>
      {!total && <p>Nenhuma quadra neste escopo.</p>}
      <dl className="visao-legenda">
        {categorias.map(({ nome, quantidade, classe }) => <div key={nome}>
          <dt><span className={'visao-ponto ' + classe} aria-hidden="true" />{nome}</dt>
          <dd>{inteiro.format(quantidade)}</dd>
        </div>)}
      </dl>
    </div>
  </div>
}

function DataDaReserva({ dia }) {
  if (!dia) return <span className="visao-data-reserva" aria-label="Data indisponível">—</span>
  const data = dataCalendario(dia)
  return <time className="visao-data-reserva" dateTime={dia} aria-label={dataCompleta.format(data)}>
    <strong>{dia.slice(8, 10)}</strong><span>{mesCurto.format(data).replace('.', '')}</span>
  </time>
}

export default function VisaoGeral({ url, arenaId, setArenaId, abrirReservas, abrirAgenda, cadastrarArena, cadastrarQuadra, gerenciarQuadra, bloquearHorarios, abrirRelatorios }) {
  const [detalhes, setDetalhes] = useState(null)
  const agora = useRelogioReservas()
  const hoje = agora.slice(0, 10)
  const inicio = semanaDe(hoje)
  const fim = somarDias(inicio, 6)
  const consultarArenas = useCallback(async signal => {
    const dados = await consultarReserva(url, '/arenas', signal)
    if (!Array.isArray(dados)) throw new Error('A API retornou uma lista de arenas inválida.')
    return dados
  }, [url])
  const locais = useConsultaAdministrativa(url, consultarArenas)
  const arenas = locais.dados ?? semArenas

  const consultarSemana = useCallback(async signal => {
    const resposta = await consultarReserva(url, '/reservas/painel?' + new URLSearchParams({ inicio, fim }), signal)
    if (!Array.isArray(resposta)) throw new Error('A API retornou um calendário inválido.')
    const dias = Array.from({ length: 7 }, (_, i) => ({ data: somarDias(inicio, i), total: 0 }))
    const porDia = new Map(dias.map(dia => [dia.data, dia]))
    for (const reserva of resposta) {
      if ((!arenaId || String(reserva.arenaId) === arenaId) && reserva.status && normalizar(reserva.status) !== 'cancelada') {
        const dia = porDia.get(reserva.data)
        if (dia) dia.total += 1
      }
    }
    return dias
  }, [url, arenaId, inicio, fim])
  const consultarPendentes = useCallback(async signal => {
    const resposta = await consultarRelatorioReservas(url, { arena: arenaId, statusReserva: 'Pendente' }, signal)
    const total = resposta.indicadores?.total
    if (total == null || !Number.isInteger(Number(total))) throw new Error('A API não retornou o total de pendências.')
    return Number(total)
  }, [url, arenaId])
  const consultarProximas = useCallback(async signal => {
    const resposta = await consultarRelatorioReservas(url, { arena: arenaId, inicio: hoje, statusReserva: 'Confirmada',
      crescente: true, exportar: true }, signal)
    if (!Array.isArray(resposta.registros) || resposta.registros.length !== Number(resposta.indicadores?.total)) {
      throw new Error('A API não retornou todas as próximas reservas.')
    }
    return resposta.registros.map(({ id, data, inicio, fim, quadra, arena, cliente, statusReserva }) =>
      ({ id, data, inicio, fim, quadra, arena, cliente, statusReserva }))
  }, [url, arenaId, hoje])
  const consultarQuadras = useCallback(async signal => {
    if (!locais.dados) return null
    const escopo = arenas.filter(arena => !arenaId || String(arena.id) === arenaId)
    if (arenaId && !escopo.length) throw new Error('A arena selecionada não está disponível.')
    const token = localStorage.getItem('token')
    const listas = await Promise.all(escopo.map(arena => consultarQuadrasArena(url, arena.id, token, signal)))
    if (listas.some(lista => !Array.isArray(lista))) throw new Error('A API retornou uma lista de quadras inválida.')
    const quadras = listas.flat()
    const porStatus = { Ativas: 0, Inativas: 0, Interditadas: 0 }
    for (const quadra of quadras) {
      const estado = normalizar(quadra.status?.descricao)
      if (/^ativ[ao]$/.test(estado)) porStatus.Ativas += 1
      if (/^inativ[ao]$/.test(estado)) porStatus.Inativas += 1
      if (/^interditad[ao]$/.test(estado)) porStatus.Interditadas += 1
    }
    return { total: quadras.length, porStatus }
  }, [url, arenaId, arenas, locais.dados])
  const semana = useConsultaAdministrativa(JSON.stringify([arenaId, inicio]), consultarSemana)
  const pendentes = useConsultaAdministrativa(arenaId, consultarPendentes)
  const proximas = useConsultaAdministrativa(JSON.stringify([arenaId, hoje]), consultarProximas)
  const situacao = useConsultaAdministrativa(JSON.stringify([arenaId, arenas.map(arena => arena.id), locais.carregando, locais.erro]), consultarQuadras)
  const consultaQuadras = locais.carregando || locais.erro ? locais : situacao
  const listaProximas = (proximas.dados ?? []).filter(reserva => apresentarReserva(reserva, agora).aba === 'Próximas')
    .sort(compararReservas)
  const falhou = [semana, pendentes, proximas, consultaQuadras].some(consulta => consulta.erro)
  const outrosStatus = situacao.dados && situacao.dados.total - secoes.reduce((total, chave) => total + situacao.dados.porStatus[chave], 0)

  return <section className="visao-geral gestao">
    {detalhes != null && <DetalhesReserva key={detalhes} url={url} id={detalhes} fechar={() => setDetalhes(null)} variante="gestao" />}
    <header className="visao-topo">
      <div><h1>Visão geral</h1><time className="visao-data-hoje" dateTime={hoje}>
        {dataLonga.format(dataCalendario(hoje))}
      </time></div>
      <div className="gestao-filtros visao-seletor">
        <Campo rotulo="Arena"><select value={arenaId} disabled={locais.carregando || !!locais.erro}
          onChange={evento => setArenaId(evento.target.value)}>
          <option value="">Todas as arenas</option>
          {arenaId && !arenas.some(arena => String(arena.id) === arenaId) && <option value={arenaId}>Arena selecionada</option>}
          {arenas.map(arena => <option key={arena.id} value={arena.id}>{arena.nome}</option>)}
        </select></Campo>
      </div>
    </header>

    {falhou && <div className="visao-erro">
      <Aviso erro>Alguns dados do painel não puderam ser carregados.</Aviso>
      <Botao variante="secundario" onClick={() => {
        for (const consulta of [semana, pendentes, proximas, consultaQuadras]) if (consulta.erro) consulta.recarregar()
      }}>Tentar novamente</Botao>
    </div>}

    <div className="visao-indicadores">
      <Indicador titulo="Reservas de hoje" icone="agenda" valor={semana.dados?.find(dia => dia.data === hoje)?.total}
        consulta={semana} descricao="Reservas de hoje, exceto canceladas." />
      <Indicador titulo="Reservas pendentes" icone="relogio" valor={pendentes.dados} consulta={pendentes} descricao="Reservas registradas como pendentes." />
      <Indicador titulo="Quadras ativas" icone="quadra" valor={situacao.dados?.porStatus.Ativas} consulta={consultaQuadras} descricao="Quadras com cadastro ativo." />
      <Indicador titulo="Próximas reservas" icone="seta" valor={listaProximas.length} consulta={proximas} descricao="Reservas confirmadas cujo horário de término ainda não passou." />
    </div>

    <div className="visao-paineis">
      <section className="visao-card">
        <header className="visao-secao-topo">
          <h2 title="Inclui reservas com status, exceto canceladas.">Reservas na semana</h2>
          <span className="visao-periodo">{dataCurta.format(dataCalendario(inicio))} – {dataCurta.format(dataCalendario(fim))}</span>
        </header>
        <Estados carregando={semana.carregando} vazio={semana.erro && 'Dados da semana indisponíveis.'}>
          {semana.dados && <GraficoSemanal dias={semana.dados} />}
        </Estados>
      </section>

      <section className="visao-card">
        <h2>Situação das quadras</h2>
        <Estados carregando={consultaQuadras.carregando}
          vazio={(consultaQuadras.erro || !situacao.dados) && 'Situação das quadras indisponível.'}>
          {situacao.dados && <RoscaQuadras {...situacao.dados} outros={outrosStatus} />}
        </Estados>
      </section>
    </div>

    <section className="visao-card">
      <header className="visao-secao-topo"><h2>Próximas reservas</h2>
        <Botao variante="secundario" onClick={() => abrirReservas(arenaId)}>Ver todas as reservas</Botao></header>
      <Estados carregando={proximas.carregando} vazio={proximas.erro ? 'Não foi possível carregar as próximas reservas.' :
        !listaProximas.length && 'Nenhuma reserva confirmada prevista para este escopo.'}>
        <ul className="visao-reservas">
          {listaProximas.slice(0, 5).map(reserva => <li key={reserva.id}>
            <DataDaReserva dia={reserva.data} />
            <div className="visao-reserva-local"><strong>{reserva.quadra || 'Quadra indisponível'}</strong>
              {reserva.arena && <span>{reserva.arena}</span>}</div>
            <span className="visao-reserva-hora">{horaReserva(reserva.inicio)}–{horaReserva(reserva.fim)}</span>
            {reserva.cliente && <span className="visao-reserva-cliente">{reserva.cliente}</span>}
            <Botao className="visao-reserva-abrir" variante="secundario" onClick={() => setDetalhes(reserva.id)}
              aria-label={'Ver detalhes da reserva ' + reserva.id}>Detalhes <Icone nome="seta" /></Botao>
          </li>)}
        </ul>
      </Estados>
    </section>

    <section className="visao-acoes">
      <h2>Ações rápidas</h2>
      <div className="gestao-acoes">
        <Botao variante="secundario" onClick={abrirAgenda}><Icone nome="agenda" />Abrir agenda</Botao>
        <Botao variante="secundario" onClick={cadastrarArena}><Icone nome="mais" />Cadastrar arena</Botao>
        <Botao variante="secundario" onClick={() => cadastrarQuadra(arenaId)}><Icone nome="mais" />Cadastrar quadra</Botao>
        <Botao variante="secundario" onClick={() => abrirReservas(arenaId)}><Icone nome="lista" />Consultar reservas</Botao>
        <Botao variante="secundario" onClick={() => gerenciarQuadra(arenaId)}><Icone nome="quadra" />Gerenciar quadra</Botao>
        <Botao variante="secundario" onClick={() => bloquearHorarios(arenaId)}><Icone nome="bloquear" />Bloquear horários</Botao>
        <Botao variante="secundario" onClick={abrirRelatorios}><Icone nome="relatorio" />Acessar relatórios</Botao>
      </div>
    </section>
  </section>
}
