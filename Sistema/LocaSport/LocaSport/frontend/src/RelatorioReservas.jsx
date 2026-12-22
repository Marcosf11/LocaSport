import { Aviso, Estados } from './GestaoUI'
import { requisicaoConta } from './auth'
import { consultaRelatorio, validarExportacao } from './paginacaoReservas'
import { useEffect, useRef, useState } from 'react'
import DetalhesReserva from './DetalhesReserva'
import { consultarRelatorio, consultarReserva, dataReserva, horaReserva, moedaReserva, formaPagamento } from './dadosReserva'

const titulos = ['Reserva', 'Cliente', 'Arena', 'Quadra', 'Data', 'Horário', 'Locação', 'Taxa', 'Restante na arena',
  'Forma de pagamento', 'Status do pagamento', 'Status da reserva']
const indicadores = [
  ['total', 'Total de reservas'], ['confirmadas', 'Confirmadas'], ['pendentes', 'Pendentes'], ['canceladas', 'Canceladas'],
  ['locacoesPrevistas', 'Valor previsto das locações', true], ['taxasRecebidas', 'Taxas recebidas (bruto)', true],
  ['taxasEstornadas', 'Taxas estornadas', true], ['taxasRetidas', 'Taxas retidas por cancelamento em menos de 24h', true]
]
const vazio = { administrador: '', inicio: '', fim: '', arena: '', quadra: '', cliente: '', statusReserva: '', statusPagamento: '', formaPagamento: '' }
const linha = r => [r.id, r.cliente, r.arena, r.quadra, dataReserva(r.data),
  `${horaReserva(r.inicio)}–${horaReserva(r.fim)}`, moedaReserva(r.valorTotal), moedaReserva(r.valorTaxa),
  moedaReserva(r.valorRestante), formaPagamento(r.formaPagamento), r.statusPagamento, r.statusReserva]
async function baixarExcel(resultado, signal) {
  const { default: ExcelJS } = await import('exceljs')
  const livro = new ExcelJS.Workbook()
  const resumo = livro.addWorksheet('Indicadores')
  resumo.columns = [{ header: 'Indicador', width: 53 }, { header: 'Valor', width: 18 }]
  for (const [chave, titulo, monetario] of indicadores) {
    const registro = resumo.addRow([titulo, resultado.indicadores[chave]])
    if (monetario) registro.getCell(2).numFmt = '"R$" #,##0.00'
  }

  const planilha = livro.addWorksheet('Reservas', { views: [{ state: 'frozen', ySplit: 1 }] })
  planilha.columns = titulos.map((header, i) => ({ header, width: [10, 26, 22, 22, 13, 16, 15, 15, 19, 22, 22, 20][i] }))
  planilha.getRow(1).font = { bold: true }
  resumo.getRow(1).font = { bold: true }
  planilha.autoFilter = 'A1:L1'
  for (const reserva of resultado.registros) {
    const campos = linha(reserva)
    campos.splice(6, 3, reserva.valorTotal, reserva.valorTaxa, reserva.valorRestante)
    planilha.addRow(campos)
  }
  for (const coluna of [7, 8, 9]) planilha.getColumn(coluna).numFmt = '"R$" #,##0.00'

  const arquivo = new Blob([await livro.xlsx.writeBuffer()], {
    type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'
  })
  if (signal.aborted) return
  const endereco = URL.createObjectURL(arquivo)
  const link = document.createElement('a')
  link.href = endereco
  link.download = 'reservas-locasport.xlsx'
  link.click()
  setTimeout(() => URL.revokeObjectURL(endereco), 1000)
}

async function baixarPDF(resultado, signal) {
  const [{ jsPDF }, { autoTable }] = await Promise.all([import('jspdf'), import('jspdf-autotable')])
  if (signal.aborted) return
  const pdf = new jsPDF({ orientation: 'landscape' })
  pdf.setFontSize(17)
  pdf.text('Relatório de reservas LocaSport', 12, 14)
  autoTable(pdf, {
    startY: 19, margin: 12, head: [['Indicador', 'Valor']],
    body: indicadores.map(([chave, titulo, monetario]) =>
      [titulo, monetario ? moedaReserva(resultado.indicadores[chave]) : resultado.indicadores[chave]]),
    styles: { fontSize: 8, cellPadding: 1.4 }, headStyles: { fillColor: [20, 65, 74] }
  })
  autoTable(pdf, {
    startY: pdf.lastAutoTable.finalY + 6, margin: 12, head: [titulos],
    body: resultado.registros.map(r => linha(r).map(valor => valor ?? '—')),
    styles: { fontSize: 7, cellPadding: 1.3 }, headStyles: { fillColor: [20, 65, 74] },
    rowPageBreak: 'avoid'
  })
  pdf.save('reservas-locasport.pdf')
}

function Tabela({ registros, abrir }) {
  return <table className="tabela-relatorio">
    <thead><tr>{titulos.map(t => <th key={t}>{t}</th>)}{abrir && <th>Ações</th>}</tr></thead>
    <tbody>{registros.map(r => <tr key={r.id}>
      {linha(r).map((valor, i) => <td key={titulos[i]}>{valor ?? '—'}</td>)}
      {abrir && <td><button type="button" onClick={() => abrir(r.id)}>Visualizar detalhes</button></td>}
    </tr>)}</tbody>
  </table>
}

export default function RelatorioReservas({ financeiro: mostrarValores, global, url, atualizarResumo, exportarCSV, carregandoResumo }) {
  const [filtrosAbertos, setFiltrosAbertos] = useState(false)
  const botaoFiltros = useRef(null)
  const [rascunho, setRascunho] = useState(vazio)
  const [filtros, setFiltros] = useState(vazio)
  const [pagina, setPagina] = useState(0)
  const [crescente, setCrescente] = useState(false)
  const [resposta, setResposta] = useState(null)
  const [gestores, setGestores] = useState([])
  useEffect(() => {
    if (!global) return
    const controle = new AbortController()
    requisicaoConta('/api/superadmin/administradores', { signal: controle.signal })
      .then(setGestores).catch(() => { if (!controle.signal.aborted) setGestores([]) })
    return () => controle.abort()
  }, [global])
  const [opcoes, setOpcoes] = useState([])
  const [recargaOpcoes, setRecargaOpcoes] = useState(0)
  const [erroOpcoes, setErroOpcoes] = useState('')
  const [detalhes, setDetalhes] = useState(null)
  const exportacao = useRef(null)
  const [exportando, setExportando] = useState(false)
  const [erroExportacao, setErroExportacao] = useState('')
  const [versao, setVersao] = useState(0)
  const financeiro = useRef(null)
  const { chave, completo: endpoint, pagina: somentePagina } = consultaRelatorio(filtros, versao, pagina, crescente)
  const atual = resposta?.endpoint === endpoint ? resposta : null

  useEffect(() => {
    const controle = new AbortController()
    const anterior = financeiro.current
    const reutilizar = anterior?.url === url && anterior.chave === chave
    consultarRelatorio(url, reutilizar ? somentePagina : endpoint, controle.signal).then(dados => {
      if (controle.signal.aborted) return
      const { indicadores, limiteExportacao } = reutilizar ? anterior : dados
      if (!Array.isArray(dados?.registros) || indicadores?.total == null || limiteExportacao == null) {
        throw new Error('Relatório incompleto. Clique em Atualizar para tentar novamente.')
      }
      financeiro.current = { url, chave, indicadores, limiteExportacao }
      setResposta({ endpoint, dados: { registros: dados.registros, indicadores, limiteExportacao } })
    })
      .catch(erro => { if (!controle.signal.aborted) setResposta({ endpoint, erro: erro.message }) })
    return () => {
      controle.abort()
      exportacao.current?.abort()
    }
  }, [url, endpoint, somentePagina, chave])

  useEffect(() => {
    const controle = new AbortController()
    consultarRelatorio(url, '/reservas/painel/relatorio/opcoes', controle.signal).then(({ arenas, quadras }) =>
      setOpcoes(arenas.map(arena => ({ ...arena, quadras: quadras.filter(q => q.arenaId === arena.id) })))
    ).catch(erro => { if (!controle.signal.aborted) setErroOpcoes(erro.message) })
    return () => controle.abort()
  }, [url, recargaOpcoes])

  async function exportar(tipo) {
    if (exportacao.current || !atual?.dados || (tipo !== 'csv' && excedido)) return
    const controle = new AbortController()
    exportacao.current = controle
    setExportando(true)
    setErroExportacao('')
    try {
      if (tipo === 'csv') {
        await exportarCSV(controle.signal, atual.dados.limiteExportacao)
        return
      }
      const dados = await consultarReserva(url, endpoint + '&exportar=true', controle.signal)
      if (controle.signal.aborted) return
      validarExportacao(dados)
      if (tipo === 'excel') await baixarExcel(dados, controle.signal)
      else await baixarPDF(dados, controle.signal)
    } catch (erro) {
      if (!controle.signal.aborted) setErroExportacao(erro.message)
    } finally {
      exportacao.current = null
      setExportando(false)
    }
  }

  function campo(nome, valor) {
    setRascunho(atual => ({ ...atual, [nome]: valor, ...(nome === 'arena' ? { quadra: '' } : {}) }))
  }

  function aplicar(valores) {
    setErroExportacao('')
    setFiltros(valores)
    setPagina(0)
    setVersao(valor => valor + 1)
  }

  function selecao(nome, titulo, valores) {
    return <label>{titulo}<select value={rascunho[nome]} onChange={event => campo(nome, event.target.value)}>
      <option value="">Todos</option>{valores.map(([id, rotulo]) => <option key={id} value={id}>{rotulo}</option>)}
    </select></label>
  }

  const quadras = opcoes.filter(a => !rascunho.arena || String(a.id) === rascunho.arena)
    .flatMap(a => a.quadras.map(q => [q.id, rascunho.arena ? q.descricao : `${a.nome} · ${q.descricao}`]))
  const dados = atual?.dados
  const excedido = dados && dados.indicadores.total > dados.limiteExportacao
  const quantidadeFiltros = Object.values(filtros).filter(valor => valor.trim()).length
  const arenaAplicada = opcoes.find(arena => String(arena.id) === filtros.arena)
  const periodoAplicado = filtros.inicio && filtros.fim
    ? `${dataReserva(filtros.inicio)} a ${dataReserva(filtros.fim)}`
    : filtros.inicio ? `A partir de ${dataReserva(filtros.inicio)}`
      : filtros.fim ? `Até ${dataReserva(filtros.fim)}` : 'Todas as datas'

  return <section className="relatorio-reservas">
    <div className="indicadores-relatorios" aria-label="Indicadores do relatório">
      {indicadores.filter(([, , valor]) => Boolean(valor) === mostrarValores).map(([chave, titulo, monetario]) => <article className="indicador-relatorio" key={chave}>
        <span>{titulo}</span>
        <strong>{dados ? (monetario ? moedaReserva(dados.indicadores[chave]) : dados.indicadores[chave]) : '—'}</strong>
      </article>)}
    </div>
    <div className="painel-relatorio painel-lista-reservas">
      <header className="barra-relatorio-reservas">
        <h2>{mostrarValores ? 'Valores das reservas' : 'Relatório de reservas'}</h2>
        <div className="acoes-relatorios">
          <button ref={botaoFiltros} className="botao-secundario-relatorio botao-filtros-relatorio" type="button"
            aria-expanded={filtrosAbertos} aria-controls="filtros-relatorio-reservas"
            onClick={() => setFiltrosAbertos(abertos => !abertos)}>
            <span className="icone-filtros-relatorio" aria-hidden="true" />
            Filtros
            {quantidadeFiltros > 0 && <span className="contador-filtros-relatorio"
              aria-label={`${quantidadeFiltros} filtros ativos`}>{quantidadeFiltros}</span>}
          </button>
          <button className="botao-secundario-relatorio" type="button" disabled={carregandoResumo}
            onClick={() => {
              atualizarResumo()
              setVersao(valor => valor + 1)
              if (erroOpcoes) {
                setErroOpcoes('')
                setRecargaOpcoes(valor => valor + 1)
              }
            }}>{carregandoResumo ? 'Atualizando…' : 'Atualizar'}</button>
          <div className="exportacoes-relatorio" role="group" aria-label="Exportações">
            <button className="botao-secundario-relatorio" type="button" aria-label="Exportar PDF"
              disabled={!dados || exportando || excedido} onClick={() => exportar('pdf')}>PDF</button>
            <button className="botao-secundario-relatorio" type="button" aria-label="Exportar Excel"
              disabled={!dados || exportando || excedido} onClick={() => exportar('excel')}>Excel</button>
            <button className="botao-secundario-relatorio" type="button" aria-label="Exportar resumo CSV"
              disabled={carregandoResumo || exportando || !dados} onClick={() => exportar('csv')}>CSV</button>
          </div>
        </div>
      </header>
      <form id="filtros-relatorio-reservas" className="painel-filtros-relatorio" hidden={!filtrosAbertos}
        onSubmit={event => {
          event.preventDefault()
          aplicar(rascunho)
          setFiltrosAbertos(false)
          botaoFiltros.current?.focus()
        }}>
        <div className="filtros-relatorio-reservas">
          <label>Data inicial<input type="date" value={rascunho.inicio} max={rascunho.fim || undefined} onChange={e => campo('inicio', e.target.value)} /></label>
          <label>Data final<input type="date" value={rascunho.fim} min={rascunho.inicio || undefined} onChange={e => campo('fim', e.target.value)} /></label>
          {global && selecao('administrador', 'Responsável atual', gestores.map(g => [g.id, g.nome + ' · ' + g.email]))}
          {selecao('arena', 'Arena', opcoes.map(a => [a.id, a.nome]))}
          {selecao('quadra', 'Quadra', quadras)}
          <label>Nome do cliente<input value={rascunho.cliente} onChange={e => campo('cliente', e.target.value)} /></label>
          {selecao('statusReserva', 'Status da reserva', ['Confirmada', 'Pendente', 'Cancelada', 'Expirada', 'Ativo'].map(v => [v, v]))}
          {selecao('statusPagamento', 'Status do pagamento', ['Aprovado', 'Pendente', 'Expirado', 'Recusado', 'Estornado', 'Simulado', 'Sem cobrança'].map(v => [v, v]))}
          {selecao('formaPagamento', 'Forma de pagamento', [['PIX', 'Pix'], ['CARTAO_CREDITO', 'Cartão de crédito'], ['CARTAO_DEBITO', 'Cartão de débito']])}
        </div>
        <div className="acoes-relatorios acoes-painel-filtros">
          <button className="botao-secundario-relatorio" type="button" onClick={() => { setRascunho(vazio); aplicar(vazio) }}>Limpar filtros</button>
          <button className="botao-principal-relatorio" type="submit">Aplicar filtros</button>
        </div>
      </form>
      <p className="filtros-aplicados-relatorio" aria-live="polite">
        {periodoAplicado} · {arenaAplicada?.nome ?? (filtros.arena ? 'Arena selecionada' : 'Todas as arenas')}
      </p>
      {erroOpcoes && <Aviso erro>Filtros indisponíveis. {erroOpcoes}</Aviso>}
      {atual?.erro && <Aviso erro>{atual.erro}</Aviso>}
      {erroExportacao && <Aviso erro>{erroExportacao}</Aviso>}
      {excedido && <p role="status">Há {dados.indicadores.total} reservas. Para exportar em PDF ou Excel,
        restrinja o período ou os filtros a até {dados.limiteExportacao} reservas.</p>}
      {exportando && <p role="status">Preparando exportação…</p>}
      {!atual && <Estados carregando />}
      {dados && <>
        {dados.registros.length ? <div className="tabela-responsiva-relatorio" tabIndex={0}
          role="region" aria-label="Tabela de reservas"><Tabela registros={dados.registros} abrir={setDetalhes} /></div>
          : <Estados vazio="Nenhuma reserva encontrada para os filtros selecionados." />}
        <div className="paginacao-relatorio acoes-relatorios">
          <button className="botao-secundario-relatorio" type="button" onClick={() => { setCrescente(!crescente); setPagina(0) }}>Data {crescente ? 'crescente' : 'decrescente'}</button>
          <button className="botao-secundario-relatorio" type="button" disabled={!pagina} onClick={() => setPagina(pagina - 1)}>Anterior</button>
          <span>Página {pagina + 1}</span>
          <button className="botao-secundario-relatorio" type="button" disabled={(pagina + 1) * 25 >= dados.indicadores.total} onClick={() => setPagina(pagina + 1)}>Próxima</button>
        </div>
      </>}
    </div>
    {detalhes && <DetalhesReserva url={url} id={detalhes} fechar={() => setDetalhes(null)} />}
  </section>
}

