import { Fragment, useCallback, useMemo, useState } from 'react'
import './ReservasPainel.css'
import DetalhesReserva from './DetalhesReserva'
import { Aviso, Botao, Campo, Estados, Paginacao, Status } from './GestaoUI'
import { dataReserva, horaReserva, moedaReserva, formaPagamento } from './dadosReserva'
import {
  abasReservas, apresentarReserva, compararReservas, consultarOpcoesReservas,
  consultarRelatorioReservas, normalizar, useConsultaAdministrativa, useRelogioReservas
} from './reservasAdministrativo'

const filtrosVazios = { inicio: '', fim: '', arena: '', quadra: '', statusReserva: '', statusPagamento: '', formaPagamento: '' }
const vazio = []
const porPagina = 12
const mesAno = new Intl.DateTimeFormat('pt-BR', { timeZone: 'UTC', month: 'long', year: 'numeric' })

function nomeMes(data) {
  return data ? mesAno.format(new Date(data.slice(0, 7) + '-01T00:00:00Z')) : 'Data indisponível'
}

export default function ReservasPainel({ url, arenaInicial = '' }) {
  const [detalhes, setDetalhes] = useState(null)
  const [aba, setAba] = useState(abasReservas[0])
  const [filtros, setFiltros] = useState(() => ({ ...filtrosVazios, arena: arenaInicial }))
  const [periodo, setPeriodo] = useState({ inicio: '', fim: '' })
  const [filtrosAbertos, setFiltrosAbertos] = useState(false)
  const [busca, setBusca] = useState('')
  const [pagina, setPagina] = useState(1)
  const agora = useRelogioReservas()
  const { inicio, fim, arena, quadra, statusReserva, statusPagamento, formaPagamento: metodo } = filtros

  const consultar = useCallback(async signal => {
    const resposta = await consultarRelatorioReservas(url, { inicio, fim, arena, quadra, exportar: true }, signal)
    if (!Array.isArray(resposta?.registros) || resposta.registros.length !== Number(resposta.indicadores?.total)) {
      throw new Error('A API não retornou todas as reservas do período. Tente novamente.')
    }
    return resposta.registros.map(({ id, data, inicio, fim, arena, quadra, cliente, statusReserva, valorTotal, statusPagamento, formaPagamento }) =>
      ({ id, data, inicio, fim, arena, quadra, cliente, statusReserva, valorTotal, statusPagamento, formaPagamento }))
  }, [url, inicio, fim, arena, quadra])
  const consultarOpcoes = useCallback(signal => consultarOpcoesReservas(url, signal), [url])
  const resultado = useConsultaAdministrativa(JSON.stringify([url, inicio, fim, arena, quadra]), consultar)
  const opcoes = useConsultaAdministrativa(url, consultarOpcoes)

  const registros = resultado.dados ?? vazio
  const arenas = opcoes.dados?.arenas ?? vazio
  const quadras = (opcoes.dados?.quadras ?? vazio).filter(item => !arena || String(item.arenaId) === arena)
  const opcoesDe = campo => [...new Set(registros.map(item => item[campo]).filter(Boolean))].sort((a, b) => a.localeCompare(b, 'pt-BR'))
  const estadosReserva = opcoesDe('statusReserva')
  const estadosPagamento = opcoesDe('statusPagamento')
  const meios = opcoesDe('formaPagamento')
  const termo = normalizar(busca).replace(/^#/, '')

  const porAba = useMemo(() => {
    const grupos = Object.fromEntries(abasReservas.map(nome => [nome, []]))
    for (const reserva of registros) {
      if (statusReserva && reserva.statusReserva !== statusReserva) continue
      if (statusPagamento && reserva.statusPagamento !== statusPagamento) continue
      if (metodo && reserva.formaPagamento !== metodo) continue
      if (termo && ![reserva.cliente, reserva.quadra, reserva.arena, reserva.id].some(valor => normalizar(valor).includes(termo))) continue
      const classificacao = apresentarReserva(reserva, agora)
      grupos[classificacao.aba].push({ ...reserva, rotulo: classificacao.rotulo })
    }
    grupos.Próximas.sort(compararReservas)
    grupos.Pendentes.sort(compararReservas)
    grupos.Histórico.sort((a, b) => compararReservas(b, a))
    return grupos
  }, [registros, statusReserva, statusPagamento, metodo, termo, agora])

  const reservas = porAba[aba]
  const paginaAtual = Math.min(pagina, Math.max(1, Math.ceil(reservas.length / porPagina)))
  const visiveis = reservas.slice((paginaAtual - 1) * porPagina, paginaAtual * porPagina)

  function atualizar(campo, valor) {
    setFiltros(anterior => ({ ...anterior, [campo]: valor,
      ...(campo === 'arena' ? { quadra: '' } : {}) }))
    setPagina(1)
  }

  function limpar() {
    setFiltros(filtrosVazios)
    setPeriodo({ inicio: '', fim: '' })
    setBusca('')
    setPagina(1)
  }

  function selecionar(rotulo, campo, valores, vazio, rotular = texto => texto) {
    return <Campo rotulo={rotulo}><select value={filtros[campo]} onChange={evento => atualizar(campo, evento.target.value)}
      disabled={resultado.carregando || (!valores.length && !filtros[campo])}>
      <option value="">{vazio}</option>
      {filtros[campo] && !valores.includes(filtros[campo]) &&
        <option value={filtros[campo]}>{rotular(filtros[campo])}</option>}
      {valores.map(valor => <option key={valor} value={valor}>{rotular(valor)}</option>)}
    </select></Campo>
  }

  const filtrosAtivos = [
    [inicio && 'De ' + dataReserva(inicio), 'inicio'],
    [fim && 'Até ' + dataReserva(fim), 'fim'],
    [arena && (arenas.find(item => String(item.id) === arena)?.nome || 'Arena selecionada'), 'arena'],
    [quadra && (quadras.find(item => String(item.id) === quadra)?.descricao || 'Quadra selecionada'), 'quadra'],
    [statusReserva, 'statusReserva'], [statusPagamento, 'statusPagamento'], [metodo && formaPagamento(metodo), 'formaPagamento']
  ].filter(([texto]) => texto)

  return <section className="reservas-painel gestao">
    {detalhes != null && <DetalhesReserva key={detalhes} url={url} id={detalhes} fechar={() => setDetalhes(null)} variante="gestao" />}
    <header className="reservas-topo">
      <h1>Reservas</h1><p>Acompanhe as reservas das suas arenas.</p>
    </header>

    <nav className="gestao-abas reservas-abas" aria-label="Situação das reservas">
      {abasReservas.map(nome => <Botao key={nome} variante="secundario" aria-pressed={aba === nome}
        onClick={() => { setAba(nome); setPagina(1) }}>
        {nome}{resultado.dados && <span className="reservas-contador">{porAba[nome].length}</span>}
      </Botao>)}
    </nav>

    <div className="reservas-busca gestao-filtros">
      <Campo rotulo="Pesquisar reservas"><input type="search" value={busca}
        placeholder="Cliente, quadra, arena ou número da reserva"
        onChange={evento => { setBusca(evento.target.value); setPagina(1) }} /></Campo>
      <Botao variante="secundario" aria-expanded={filtrosAbertos} aria-controls="filtros-reservas"
        onClick={() => setFiltrosAbertos(!filtrosAbertos)}>Filtros{filtrosAtivos.length > 0 && ' (' + filtrosAtivos.length + ')'}</Botao>
    </div>

    <form id="filtros-reservas" className="reservas-filtros" hidden={!filtrosAbertos} onSubmit={evento => {
      evento.preventDefault()
      setFiltros(anterior => ({ ...anterior, ...periodo }))
      setPagina(1)
    }}>
      <div className="gestao-filtros">
        <Campo rotulo="Data inicial"><input type="date" value={periodo.inicio} max={periodo.fim || undefined}
          onChange={evento => setPeriodo({ ...periodo, inicio: evento.target.value })} /></Campo>
        <Campo rotulo="Data final"><input type="date" value={periodo.fim} min={periodo.inicio || undefined}
          onChange={evento => setPeriodo({ ...periodo, fim: evento.target.value })} /></Campo>
        <Campo rotulo="Arena"><select value={arena} disabled={opcoes.carregando || !!opcoes.erro}
          onChange={evento => atualizar('arena', evento.target.value)}>
          <option value="">Todas as arenas</option>
          {arena && !arenas.some(item => String(item.id) === arena) && <option value={arena}>Arena selecionada</option>}
          {arenas.map(item => <option key={item.id} value={item.id}>{item.nome}</option>)}
        </select></Campo>
        <Campo rotulo="Quadra"><select value={quadra} disabled={opcoes.carregando || !!opcoes.erro}
          onChange={evento => atualizar('quadra', evento.target.value)}>
          <option value="">Todas as quadras</option>
          {quadras.map(item => <option key={item.id} value={item.id}>
            {arena ? item.descricao : item.descricao + ' · ' + (arenas.find(local => local.id === item.arenaId)?.nome ?? '')}
          </option>)}
        </select></Campo>
        {selecionar('Status da reserva', 'statusReserva', estadosReserva, 'Todos')}
        {selecionar('Status do pagamento', 'statusPagamento', estadosPagamento, 'Todos')}
        {selecionar('Forma de pagamento', 'formaPagamento', meios, 'Todas', formaPagamento)}
      </div>
      <div className="gestao-acoes">
        <Botao variante="secundario" onClick={limpar}>Limpar filtros</Botao>
        <Botao type="submit">Aplicar período</Botao>
      </div>
    </form>

    {filtrosAtivos.length > 0 && <ul className="reservas-filtros-ativos" aria-label="Filtros ativos">
      {filtrosAtivos.map(([texto, campo]) => <li key={campo}>
        <button type="button" aria-label={'Remover filtro ' + texto} onClick={() => {
          if (campo === 'inicio' || campo === 'fim') setPeriodo(atual => ({ ...atual, [campo]: '' }))
          atualizar(campo, '')
        }}>{texto} <span aria-hidden="true">×</span></button>
      </li>)}
    </ul>}
    {opcoes.erro && <div><Aviso erro>Não foi possível carregar as opções de arena e quadra.</Aviso>
      <Botao variante="secundario" onClick={opcoes.recarregar}>Tentar carregar os filtros</Botao></div>}

    {resultado.erro ? <div><Aviso erro>{resultado.erro}</Aviso>
      <Botao variante="secundario" onClick={resultado.recarregar}>Tentar novamente</Botao></div> : <>
      {!resultado.carregando && <p className="gestao-contagem" role="status">{reservas.length} {reservas.length === 1 ? 'resultado' : 'resultados'}</p>}
      <Estados carregando={resultado.carregando} vazio={!reservas.length && 'Nenhuma reserva encontrada para esta aba e os filtros selecionados.'}>
        <div className="reservas-tabela-rolagem" role="region" aria-label="Lista de reservas" tabIndex={0}>
          <table className="reservas-tabela" aria-label={'Reservas — ' + aba}>
            <thead><tr><th>Data e horário</th><th>Quadra e arena</th><th>Cliente</th><th>Valor total</th><th>Status</th><th>Ação</th></tr></thead>
            <tbody>{visiveis.map((reserva, indice) => <Fragment key={reserva.id}>
              {aba === 'Histórico' && (indice === 0 || reserva.data?.slice(0, 7) !== visiveis[indice - 1].data?.slice(0, 7)) &&
                <tr className="reservas-mes"><th colSpan="6" scope="colgroup">{nomeMes(reserva.data)}</th></tr>}
              <tr>
                <td><strong>{dataReserva(reserva.data)}</strong><small>{horaReserva(reserva.inicio)}–{horaReserva(reserva.fim)}</small></td>
                <td><strong>{reserva.quadra || '—'}</strong><small>{reserva.arena || '—'}</small></td>
                <td>{reserva.cliente || '—'}<small>#{reserva.id}</small></td>
                <td className="reservas-valor">{moedaReserva(reserva.valorTotal)}</td>
                <td className={'reserva-status reserva-status-' + normalizar(reserva.rotulo).split(' ')[0]}><Status valor={reserva.rotulo} /></td>
                <td><Botao variante="secundario" onClick={() => setDetalhes(reserva.id)}
                  aria-label={'Ver detalhes da reserva ' + reserva.id}>Detalhes</Botao></td>
              </tr>
            </Fragment>)}</tbody>
          </table>
        </div>
        <Paginacao pagina={paginaAtual} porPagina={porPagina} total={reservas.length} navegar={setPagina} />
      </Estados>
    </>}
  </section>
}
