import { Abas, Aviso, Botao, Estados } from './GestaoUI'
import { useCallback, useState } from 'react'
import { consultarRelatorio, consultarReserva } from './dadosReserva'
import { useConsultaAdministrativa } from './reservasAdministrativo'
import './Relatorios.css'
import RelatorioReservas from './RelatorioReservas'

const API_URL = '/backend'

const DIAS = {
  SEGUNDA_FEIRA: 'Segunda-feira',
  TERCA_FEIRA: 'Terça-feira',
  QUARTA_FEIRA: 'Quarta-feira',
  QUINTA_FEIRA: 'Quinta-feira',
  SEXTA_FEIRA: 'Sexta-feira',
  SABADO: 'Sábado',
  DOMINGO: 'Domingo'
}

function formatarMoeda(valor) {
  const numero = Number(valor)
  if (!Number.isFinite(numero)) return 'Não informado'
  return numero.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })
}

function formatarHora(valor) {
  return valor ? String(valor).slice(0, 5) : '--:--'
}

function escaparCSV(valor) {
  let texto = String(valor ?? '')
  if (/^[=+@-]/.test(texto)) texto = `'${texto}`
  return `"${texto.replace(/"/g, '""')}"`
}

async function consultarResumo(signal) {
  const dados = await consultarRelatorio(API_URL, '/reservas/painel/relatorio/resumo', signal)
  if (!Array.isArray(dados?.indicadores?.semana) || !Array.isArray(dados.tarifas)
    || !dados.indicadores.semana.length || dados.indicadores.semana.some(dia => !Number.isFinite(dia?.total))
    || dados.indicadores.hoje == null || dados.indicadores.pendentes == null) {
    throw new Error('Resumo incompleto. Clique em Atualizar para tentar novamente.')
  }
  return { ...dados, atualizadoEm: new Date() }
}

function Relatorios({ global }) {
  const [categoria, setCategoria] = useState('Visão geral')
  const geral = categoria === 'Visão geral'
  const [pagina, setPagina] = useState(0)
  const [versao, setVersao] = useState(0)
  const resumo = useConsultaAdministrativa(versao, consultarResumo)
  const { carregando, erro: erroGeral } = resumo
  const { indicadores, tarifas: tarifasQuadras = [], atualizadoEm } = resumo.dados ?? {}
  const reservasHoje = indicadores?.hoje ?? null
  const reservasPendentes = indicadores?.pendentes ?? null
  const dadosSemana = (indicadores?.semana ?? []).map(({ data, total }, indice) => ({
    chave: data, nome: ['Seg', 'Ter', 'Qua', 'Qui', 'Sex', 'Sáb', 'Dom'][indice], quantidade: total
  }))
  const totalSemana = dadosSemana.reduce((total, item) => total + item.quantidade, 0)

  const caminho = '/reservas/dashboard/proximas?pagina=' + pagina + '&tamanho=25'
  const consultar = useCallback(async signal => {
    const lista = await consultarRelatorio(API_URL, caminho, signal)
    if (!Array.isArray(lista)) throw new Error('Próximas reservas indisponíveis.')
    return lista
  }, [caminho])
  const proximas = useConsultaAdministrativa(caminho + ':' + versao, consultar)
  const proximasReservas = proximas.dados ?? []
  const maiorQuantidade = Math.max(...dadosSemana.map(item => item.quantidade), 1)

  async function exportarCSV(signal, limite) {
    if (!indicadores || erroGeral) throw new Error('Resumo incompleto. Atualize os relatórios antes de exportar.')
    const todas = await consultarReserva(API_URL, '/reservas/dashboard/proximas?exportar=true', signal)
    if (signal.aborted) return
    if (!Array.isArray(todas) || todas.length > limite) throw new Error('Não foi possível exportar o CSV completo.')

    const linhas = [
      ['RELATÓRIOS LOCASPORT'],
      ['Gerado em', atualizadoEm ? atualizadoEm.toLocaleString('pt-BR') : new Date().toLocaleString('pt-BR')],
      [],
      ['RESUMO'],
      ['Indicador', 'Quantidade'],
      ['Reservas hoje', reservasHoje ?? 'Não disponível'],
      ['Reservas pendentes', reservasPendentes ?? 'Não disponível'],
      ['Reservas na semana atual (total dos dias retornados pela API)', totalSemana],
      [],
      ['RESERVAS POR DIA - SEMANA ATUAL'],
      ['Data', 'Dia', 'Quantidade'],
      ...dadosSemana.map(item => [item.chave, item.nome, item.quantidade]),
      [],
      ['PRÓXIMAS RESERVAS - DADOS DISPONIBILIZADOS PELA API'],
      ['Horário', 'Cliente', 'Quadra', 'Status'],
      ...todas.map(item => [
        formatarHora(item.Hora_Inicio),
        item.usuario?.nome || 'Cliente não informado',
        item.quadra?.descricao || 'Quadra não informada',
        item.status?.descricao || 'Status não informado'
      ]),
      [],
      ['TARIFAS CADASTRADAS - NÃO REPRESENTAM VALORES RECEBIDOS'],
      ['Arena', 'Quadra', 'Dia da semana', 'Início', 'Fim', 'Preço cadastrado'],
      ...tarifasQuadras.map(item => [
        item.nomeArena,
        item.nomeQuadra,
        DIAS[item.diaSemana] || item.diaSemana || 'Não informado',
        formatarHora(item.Hora_Inicio ?? item.horaInicio),
        formatarHora(item.HoraFim ?? item.horaFim),
        item.Valor ?? item.valor ?? 'Não informado'
      ])
    ]

    const csv = '\uFEFF' + linhas.map(linha => linha.map(escaparCSV).join(';')).join('\r\n')
    const arquivo = new Blob([csv], { type: 'text/csv;charset=utf-8;' })
    const endereco = URL.createObjectURL(arquivo)
    const link = document.createElement('a')
    link.href = endereco
    link.download = 'relatorio-locasport.csv'
    document.body.appendChild(link)
    link.click()
    link.remove()
    window.setTimeout(() => URL.revokeObjectURL(endereco), 1000)
  }

  return (
    <section className="pagina-relatorios">
      <header className="cabecalho-relatorios">
        <div>
          <span className="subtitulo-relatorios">GESTÃO E ACOMPANHAMENTO</span>
          <h1>Relatórios</h1>
          <p>Consulte reservas, valores e tarifas por quadra.</p>
          {atualizadoEm && <small>Última atualização: {atualizadoEm.toLocaleString('pt-BR')}</small>}
        </div>
      </header>

      <Abas itens={['Visão geral', 'Reservas', 'Financeiro', 'Quadras']} atual={categoria} selecionar={setCategoria} />
      {erroGeral && <Aviso erro>Resumo indisponível. {erroGeral}</Aviso>}
      <div hidden={!geral} className="indicadores-relatorios" aria-busy={carregando}>
        <article className="indicador-relatorio">
          <span>Reservas hoje</span>
          <strong>{carregando && reservasHoje === null ? '...' : reservasHoje ?? '--'}</strong>
          <small>Total do dia</small>
        </article>
        <article className="indicador-relatorio">
          <span>Reservas pendentes</span>
          <strong>{carregando && reservasPendentes === null ? '...' : reservasPendentes ?? '--'}</strong>
          <small>Reservas aguardando andamento</small>
        </article>
        <article className="indicador-relatorio">
          <span>Reservas na semana</span>
          <strong>{carregando ? '...' : erroGeral ? '--' : totalSemana}</strong>
          <small>De segunda a domingo</small>
        </article>
        <article className="indicador-relatorio">
          <span>Tarifas cadastradas</span>
          <strong>{carregando ? '...' : erroGeral ? '--' : tarifasQuadras.length}</strong>
          <small>Preços configurados por horário</small>
        </article>
      </div>
      <div hidden={geral || categoria === 'Quadras'}>
        <RelatorioReservas financeiro={categoria === 'Financeiro'} global={global} url={API_URL}
          atualizarResumo={() => setVersao(v => v + 1)} exportarCSV={exportarCSV}
          carregandoResumo={carregando} />
      </div>

      <div hidden={!geral} className="grade-relatorios">
        <section className="painel-relatorio painel-grafico-relatorio">
          <div className="titulo-painel-relatorio">
            <div><h2>Reservas da semana</h2><p>Segunda-feira a domingo da semana atual</p></div>
            {indicadores && <span className="total-semana-relatorio">{totalSemana} no total</span>}
          </div>
          {erroGeral ? <p className="estado-relatorio">Dados da semana indisponíveis.</p> : carregando ? <Estados carregando /> : (
            <div className="grafico-relatorio">
              {dadosSemana.map(item => (
                <div className="coluna-dia-relatorio" key={item.chave}>
                  <strong>{item.quantidade}</strong>
                  <meter className="trilho-barra-relatorio" min={0} max={maiorQuantidade}
                    value={item.quantidade} aria-label={`Reservas em ${item.nome}`} />
                  <span>{item.nome}</span>
                </div>
              ))}
            </div>
          )}
        </section>

        <section className="painel-relatorio">
          <div className="titulo-painel-relatorio"><div><h2>Próximas reservas</h2><p>Horários, clientes e situação das reservas</p></div></div>
          {proximas.erro ? <Aviso erro>{proximas.erro}</Aviso> :
            proximas.carregando ? <Estados carregando /> : proximasReservas.length === 0 ? (
            <Estados vazio="Nenhuma reserva futura." />
          ) : (
            <div className="tabela-responsiva-relatorio" tabIndex={0}>
              <table className="tabela-relatorio">
                <thead><tr><th>Horário</th><th>Cliente</th><th>Quadra</th><th>Status</th></tr></thead>
                <tbody>{proximasReservas.map((reserva, indice) => (
                  <tr key={reserva.id ?? indice}>
                    <td>{formatarHora(reserva.Hora_Inicio)}</td>
                    <td>{reserva.usuario?.nome || 'Não informado'}</td>
                    <td>{reserva.quadra?.descricao || 'Não informada'}</td>
                    <td><span className="status-relatorio">{reserva.status?.descricao || 'Não informado'}</span></td>
                  </tr>
                ))}</tbody>
              </table>
            </div>
          )}
          {(pagina > 0 || proximasReservas.length === 25) && <nav aria-label="Próximas reservas">
            <Botao variante="secundario" disabled={!pagina || proximas.carregando} onClick={() => setPagina(pagina - 1)}>Anterior</Botao>
            <span> Página {pagina + 1} </span>
            <Botao variante="secundario" disabled={proximasReservas.length < 25} onClick={() => setPagina(pagina + 1)}>Próxima</Botao>
          </nav>}
        </section>
      </div>

      <section hidden={categoria !== 'Quadras'} className="painel-relatorio painel-tarifas-relatorio">
        <div className="titulo-painel-relatorio">
          <div><h2>Tarifas cadastradas</h2><p>Preços configurados para os horários de cada quadra. Não são valores efetivamente recebidos.</p></div>
        </div>
        {erroGeral ? <p className="estado-relatorio">Tarifas indisponíveis.</p> : carregando ? <Estados carregando /> : tarifasQuadras.length === 0 ? (
          <Estados vazio="Não há tarifas cadastradas." />
        ) : (
          <div className="tabela-responsiva-relatorio" tabIndex={0}>
            <table className="tabela-relatorio">
              <thead><tr><th>Arena</th><th>Quadra</th><th>Dia</th><th>Horário</th><th>Preço cadastrado</th></tr></thead>
              <tbody>{tarifasQuadras.map((tarifa, indice) => (
                <tr key={tarifa.id ?? `${tarifa.nomeQuadra}-${indice}`}>
                  <td>{tarifa.nomeArena}</td>
                  <td>{tarifa.nomeQuadra}</td>
                  <td>{DIAS[tarifa.diaSemana] || tarifa.diaSemana || 'Não informado'}</td>
                  <td>{formatarHora(tarifa.Hora_Inicio ?? tarifa.horaInicio)} às {formatarHora(tarifa.HoraFim ?? tarifa.horaFim)}</td>
                  <td className="valor-tarifa-relatorio">{formatarMoeda(tarifa.Valor ?? tarifa.valor)}</td>
                </tr>
              ))}</tbody>
            </table>
          </div>
        )}
      </section>

    </section>
  )
}

export default Relatorios
