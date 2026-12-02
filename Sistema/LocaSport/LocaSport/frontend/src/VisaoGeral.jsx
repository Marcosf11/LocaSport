import { useCallback, useState } from 'react'
import { Aviso, Botao, Campo, Estados, Status } from './GestaoUI'
import DetalhesReserva from './DetalhesReserva'
import { consultarReserva, dataReserva, horaReserva } from './dadosReserva'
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

function Indicador({ titulo, valor, consulta, descricao, icone }) {
  return <article className="visao-card visao-indicador">
    <span className="visao-icone" aria-hidden="true">{icone}</span>
    <div><h2>{titulo}</h2>
      <strong>{consulta.carregando ? '…' : consulta.erro || valor == null ? '—' : inteiro.format(valor)}</strong>
      <p>{consulta.carregando ? 'Carregando…' : consulta.erro ? 'Consulta indisponível' : descricao}</p>
    </div>
  </article>
}

function GraficoSemanal({ dias }) {
  const maior = Math.max(...dias.map(dia => dia.total), 1)
  const passo = Math.max(1, Math.ceil(maior / 4))
  const escala = passo * 4
  const base = 136
  const altura = 110
  return <svg className="visao-grafico" viewBox="0 0 440 166" role="img"
    aria-label={dias.map((dia, i) => diasDaSemana[i] + ' ' + dataReserva(dia.data) + ': ' + dia.total).join('; ')}>
    {Array.from({ length: 5 }, (_, i) => {
      const y = base - altura * i / 4
      return <g key={i}><line x1="44" x2="432" y1={y} y2={y} className="visao-linha-grade" />
        <text x="36" y={y + 4} textAnchor="end">{inteiro.format(i * passo)}</text></g>
    })}
    {dias.map(({ data, total }, i) => {
      const x = 72 + i * 54
      const tamanho = altura * total / escala
      return <g key={data}>
        <title>{dataReserva(data)} · {total} {total === 1 ? 'reserva' : 'reservas'}</title>
        {total > 0 ? <rect x={x - 15} y={base - tamanho} width="30" height={tamanho} rx="3" className="visao-barra" /> :
          <circle cx={x} cy={base} r="3" className="visao-zero" />}
        <text x={x} y={Math.max(14, base - tamanho - 6)} textAnchor="middle">{inteiro.format(total)}</text>
        <text x={x} y="157" textAnchor="middle">{diasDaSemana[i]}</text>
      </g>
    })}
  </svg>
}

export default function VisaoGeral({ url, usuario, arenaId, setArenaId, abrirReservas, abrirAgenda, cadastrarArena, cadastrarQuadra, gerenciarQuadra, bloquearHorarios, abrirRelatorios }) {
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
      <div><h1>Visão geral</h1><p>Reservas e operação das suas arenas.</p>
        {usuario?.nome && <p className="visao-admin">{usuario.nome} · {usuario.perfil || 'Administrador'}</p>}</div>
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
      <Indicador titulo="Reservas de hoje" icone="◫" valor={semana.dados?.find(dia => dia.data === hoje)?.total}
        consulta={semana} descricao={dataReserva(hoje) + ' · exceto canceladas'} />
      <Indicador titulo="Reservas pendentes" icone="◷" valor={pendentes.dados} consulta={pendentes} descricao="Status Pendente" />
      <Indicador titulo="Quadras ativas" icone="▦" valor={situacao.dados?.porStatus.Ativas} consulta={consultaQuadras} descricao="Status Ativa" />
      <Indicador titulo="Próximas reservas" icone="↗" valor={listaProximas.length} consulta={proximas} descricao="Confirmadas ainda em aberto" />
    </div>

    <div className="visao-paineis">
      <section className="visao-card">
        <h2>Reservas na semana</h2>
        <p>{dataReserva(inicio)} a {dataReserva(fim)} · reservas com status, exceto canceladas</p>
        <Estados carregando={semana.carregando} vazio={semana.erro && 'Dados da semana indisponíveis.'}>
          {semana.dados && <GraficoSemanal dias={semana.dados} />}
        </Estados>
      </section>

      <section className="visao-card">
        <h2>Situação das quadras</h2>
        <Estados carregando={consultaQuadras.carregando}
          vazio={(consultaQuadras.erro || !situacao.dados) && 'Situação das quadras indisponível.'}>
          {situacao.dados && <dl className="visao-situacao">
            <div><dt>Total de quadras</dt><dd>{inteiro.format(situacao.dados.total)}</dd></div>
            {secoes.map(chave => <div key={chave}>
              <dt><Status valor={{ Ativas: 'Ativa', Inativas: 'Inativa', Interditadas: 'Interditada' }[chave]} /></dt>
              <dd>{inteiro.format(situacao.dados.porStatus[chave])}</dd>
            </div>)}
            {outrosStatus > 0 && <div><dt>Outros status</dt><dd>{inteiro.format(outrosStatus)}</dd></div>}
          </dl>}
        </Estados>
      </section>
    </div>

    <section className="visao-card">
      <header className="visao-secao-topo"><div><h2>Próximas reservas</h2><p>Até cinco reservas confirmadas em ordem de horário.</p></div>
        <Botao variante="secundario" onClick={() => abrirReservas(arenaId)}>Ver todas as reservas</Botao></header>
      <Estados carregando={proximas.carregando} vazio={proximas.erro ? 'Não foi possível carregar as próximas reservas.' :
        !listaProximas.length && 'Nenhuma reserva confirmada prevista para este escopo.'}>
        <div className="reservas-tabela-rolagem" role="region" aria-label="Lista de próximas reservas" tabIndex={0}>
          <table className="reservas-tabela visao-tabela" aria-label="Próximas reservas">
            <thead><tr><th>Data e horário</th><th>Quadra e arena</th><th>Cliente</th><th>Status</th><th>Ação</th></tr></thead>
            <tbody>{listaProximas.slice(0, 5).map(reserva => <tr key={reserva.id}>
              <td><strong>{dataReserva(reserva.data)}</strong><small>{horaReserva(reserva.inicio)}–{horaReserva(reserva.fim)}</small></td>
              <td><strong>{reserva.quadra || '—'}</strong><small>{reserva.arena || '—'}</small></td>
              <td>{reserva.cliente || '—'}</td><td className="reserva-status-confirmada"><Status valor={reserva.statusReserva} /></td>
              <td><Botao variante="secundario" onClick={() => setDetalhes(reserva.id)}
                aria-label={'Ver detalhes da reserva ' + reserva.id}>Detalhes</Botao></td>
            </tr>)}</tbody>
          </table>
        </div>
      </Estados>
    </section>

    <section className="visao-card visao-acoes">
      <h2>Ações rápidas</h2>
      <div className="gestao-acoes">
        <Botao variante="secundario" onClick={abrirAgenda}>Abrir agenda</Botao>
        <Botao variante="secundario" onClick={cadastrarArena}>Cadastrar arena</Botao>
        <Botao variante="secundario" onClick={() => cadastrarQuadra(arenaId)}>Cadastrar quadra</Botao>
        <Botao variante="secundario" onClick={() => abrirReservas(arenaId)}>Consultar reservas</Botao>
        <Botao variante="secundario" onClick={() => gerenciarQuadra(arenaId)}>Gerenciar quadra</Botao>
        <Botao variante="secundario" onClick={() => bloquearHorarios(arenaId)}>Bloquear horários</Botao>
        <Botao variante="secundario" onClick={abrirRelatorios}>Acessar relatórios</Botao>
      </div>
    </section>
  </section>
}
