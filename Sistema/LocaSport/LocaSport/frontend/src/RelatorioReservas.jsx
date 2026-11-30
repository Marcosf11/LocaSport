import { useEffect, useState } from 'react'
import DetalhesReserva from './DetalhesReserva'
import { consultarReserva, dataReserva, horaReserva, moedaReserva, formaPagamento } from './dadosReserva'

const titulos = ['Reserva', 'Cliente', 'Arena', 'Quadra', 'Data', 'Horário', 'Locação', 'Taxa', 'Restante na arena',
  'Forma de pagamento', 'Status do pagamento', 'Status da reserva']
const indicadores = [
  ['total', 'Total de reservas'], ['confirmadas', 'Confirmadas'], ['pendentes', 'Pendentes'], ['canceladas', 'Canceladas'],
  ['locacoesPrevistas', 'Valor previsto das locações', true], ['taxasRecebidas', 'Taxas recebidas (bruto)', true],
  ['taxasEstornadas', 'Taxas estornadas', true], ['taxasRetidas', 'Taxas retidas por cancelamento em menos de 24h', true]
]
const vazio = { inicio: '', fim: '', arena: '', quadra: '', cliente: '', statusReserva: '', statusPagamento: '', formaPagamento: '' }
const linha = r => [r.id, r.cliente, r.arena, r.quadra, dataReserva(r.data),
  `${horaReserva(r.inicio)}–${horaReserva(r.fim)}`, moedaReserva(r.valorTotal), moedaReserva(r.valorTaxa),
  moedaReserva(r.valorRestante), formaPagamento(r.formaPagamento), r.statusPagamento, r.statusReserva]
async function baixarExcel(resultado) {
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
  const endereco = URL.createObjectURL(arquivo)
  const link = document.createElement('a')
  link.href = endereco
  link.download = 'reservas-locasport.xlsx'
  link.click()
  setTimeout(() => URL.revokeObjectURL(endereco), 1000)
}

async function baixarPDF(resultado) {
  const [{ jsPDF }, { autoTable }] = await Promise.all([import('jspdf'), import('jspdf-autotable')])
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

export default function RelatorioReservas({ url }) {
  const [rascunho, setRascunho] = useState(vazio)
  const [filtros, setFiltros] = useState(vazio)
  const [pagina, setPagina] = useState(0)
  const [crescente, setCrescente] = useState(false)
  const [resposta, setResposta] = useState(null)
  const [opcoes, setOpcoes] = useState([])
  const [erroOpcoes, setErroOpcoes] = useState('')
  const [detalhes, setDetalhes] = useState(null)
  const [exportando, setExportando] = useState(false)
  const [erroExportacao, setErroExportacao] = useState('')
  const [versao, setVersao] = useState(0)
  const consulta = new URLSearchParams({ crescente, pagina, versao })
  for (const [nome, valor] of Object.entries(filtros)) {
    if (valor.trim()) consulta.set(nome, valor.trim())
  }
  const endpoint = `/reservas/painel/relatorio?${consulta}`
  const atual = resposta?.endpoint === endpoint ? resposta : null

  useEffect(() => {
    const controle = new AbortController()
    consultarReserva(url, endpoint, controle.signal).then(dados => setResposta({ endpoint, dados }))
      .catch(erro => { if (!controle.signal.aborted) setResposta({ endpoint, erro: erro.message }) })
    return () => controle.abort()
  }, [url, endpoint])

  useEffect(() => {
    const controle = new AbortController()
    consultarReserva(url, '/reservas/painel/relatorio/opcoes', controle.signal).then(({ arenas, quadras }) =>
      setOpcoes(arenas.map(arena => ({ ...arena, quadras: quadras.filter(q => q.arenaId === arena.id) })))
    ).catch(erro => { if (!controle.signal.aborted) setErroOpcoes(erro.message) })
    return () => controle.abort()
  }, [url])

  async function exportar(tipo) {
    if (exportando) return
    setExportando(true)
    setErroExportacao('')
    try {
      const dados = await consultarReserva(url, endpoint + '&exportar=true')
      if (tipo === 'excel') await baixarExcel(dados)
      else await baixarPDF(dados)
    } catch (erro) {
      setErroExportacao(erro.message)
    } finally {
      setExportando(false)
    }
  }

  function campo(nome, valor) {
    setRascunho(atual => ({ ...atual, [nome]: valor, ...(nome === 'arena' ? { quadra: '' } : {}) }))
  }

  function aplicar(valores) {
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
  const arenaAplicada = opcoes.find(arena => String(arena.id) === filtros.arena)
  const periodoAplicado = filtros.inicio && filtros.fim
    ? `${dataReserva(filtros.inicio)} a ${dataReserva(filtros.fim)}`
    : filtros.inicio ? `A partir de ${dataReserva(filtros.inicio)}`
      : filtros.fim ? `Até ${dataReserva(filtros.fim)}` : 'Todas as datas'

  return <section className="painel-relatorio">
    <h2>Relatório de reservas</h2>
    <form onSubmit={event => { event.preventDefault(); aplicar(rascunho) }}>
      <fieldset className="grupo-filtros-relatorio">
        <legend>Filtrar por data e arena</legend>
        <div className="filtros-relatorio-reservas">
        <label>Data inicial<input type="date" value={rascunho.inicio} max={rascunho.fim || undefined} onChange={e => campo('inicio', e.target.value)} /></label>
        <label>Data final<input type="date" value={rascunho.fim} min={rascunho.inicio || undefined} onChange={e => campo('fim', e.target.value)} /></label>
        {selecao('arena', 'Arena', opcoes.map(a => [a.id, a.nome]))}
        {selecao('quadra', 'Quadra', quadras)}
        </div>
      </fieldset>
      <div className="filtros-relatorio-reservas">
        <label>Nome do cliente<input value={rascunho.cliente} onChange={e => campo('cliente', e.target.value)} /></label>
        {selecao('statusReserva', 'Status da reserva', ['Confirmada', 'Pendente', 'Cancelada', 'Expirada', 'Ativo'].map(v => [v, v]))}
        {selecao('statusPagamento', 'Status do pagamento', ['Aprovado', 'Pendente', 'Expirado', 'Recusado', 'Estornado', 'Simulado', 'Sem cobrança'].map(v => [v, v]))}
        {selecao('formaPagamento', 'Forma de pagamento', [['PIX', 'Pix'], ['CARTAO_CREDITO', 'Cartão de crédito'], ['CARTAO_DEBITO', 'Cartão de débito']])}
      </div>
      <div className="acoes-relatorios">
        <button className="botao-principal-relatorio" type="submit">Filtrar</button>
        <button className="botao-secundario-relatorio" type="button" onClick={() => { setRascunho(vazio); aplicar(vazio) }}>Limpar filtros</button>
        <button className="botao-secundario-relatorio" type="button" disabled={!dados || exportando} onClick={() => exportar('pdf')}>Exportar PDF</button>
        <button className="botao-secundario-relatorio" type="button" disabled={!dados || exportando} onClick={() => exportar('excel')}>Exportar Excel</button>
      </div>
    </form>
    <p className="filtros-aplicados-relatorio" aria-live="polite">
      {periodoAplicado} · {arenaAplicada?.nome ?? (filtros.arena ? 'Arena selecionada' : 'Todas as arenas')}
    </p>
    {(erroOpcoes || atual?.erro || erroExportacao) && <p role="alert">{erroOpcoes || atual?.erro || erroExportacao}</p>}
    {exportando && <p role="status">Preparando exportação…</p>}
    {!atual && <p role="status">Carregando reservas…</p>}
    {dados && <>
      <div className="indicadores-relatorios">{indicadores.map(([chave, titulo, monetario]) =>
        <article className="indicador-relatorio" key={chave}><span>{titulo}</span>
          <strong>{monetario ? moedaReserva(dados.indicadores[chave]) : dados.indicadores[chave]}</strong></article>)}</div>
      <div className="paginacao-relatorio">
        <button type="button" onClick={() => { setCrescente(!crescente); setPagina(0) }}>Data {crescente ? 'crescente' : 'decrescente'}</button>
        <button type="button" disabled={!pagina} onClick={() => setPagina(pagina - 1)}>Anterior</button>
        <span>Página {pagina + 1}</span>
        <button type="button" disabled={(pagina + 1) * 25 >= dados.indicadores.total} onClick={() => setPagina(pagina + 1)}>Próxima</button>
      </div>
      {dados.registros.length ? <div className="tabela-responsiva-relatorio"><Tabela registros={dados.registros} abrir={setDetalhes} /></div>
        : <p>Nenhuma reserva encontrada.</p>}
    </>}
    {detalhes && <DetalhesReserva url={url} id={detalhes} fechar={() => setDetalhes(null)} />}
  </section>
}

