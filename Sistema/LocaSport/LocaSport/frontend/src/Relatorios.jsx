import { useCallback, useEffect, useMemo, useState } from 'react'
import './Relatorios.css'

const API_URL = 'https://locasport-api-b8c2gagrd8hqhmc9.southafricanorth-01.azurewebsites.net'

const DIAS = {
  SEGUNDA_FEIRA: 'Segunda-feira',
  TERCA_FEIRA: 'Terça-feira',
  QUARTA_FEIRA: 'Quarta-feira',
  QUINTA_FEIRA: 'Quinta-feira',
  SEXTA_FEIRA: 'Sexta-feira',
  SABADO: 'Sábado',
  DOMINGO: 'Domingo'
}

function dataLocalISO(data) {
  const ano = data.getFullYear()
  const mes = String(data.getMonth() + 1).padStart(2, '0')
  const dia = String(data.getDate()).padStart(2, '0')
  return `${ano}-${mes}-${dia}`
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
  if (/^[=+@\-]/.test(texto)) texto = `'${texto}`
  return `"${texto.replace(/"/g, '""')}"`
}

async function requisicao(endpoint, token) {
  const resposta = await fetch(`${API_URL}${endpoint}`, {
    headers: { Authorization: `Bearer ${token}` }
  })

  if (!resposta.ok) {
    const detalhe = await resposta.text().catch(() => '')
    throw new Error(detalhe || `Erro ${resposta.status} ao consultar ${endpoint}.`)
  }

  if (resposta.status === 204) return null
  const texto = await resposta.text()
  if (!texto) return null

  try {
    return JSON.parse(texto)
  } catch {
    return texto
  }
}

function obterDiasDaSemana() {
  const hoje = new Date()
  const dia = hoje.getDay()
  const deslocamento = dia === 0 ? -6 : 1 - dia
  const segunda = new Date(hoje)
  segunda.setDate(hoje.getDate() + deslocamento)

  return Array.from({ length: 7 }, (_, indice) => {
    const data = new Date(segunda)
    data.setDate(segunda.getDate() + indice)
    return {
      chave: dataLocalISO(data),
      nome: ['Seg', 'Ter', 'Qua', 'Qui', 'Sex', 'Sáb', 'Dom'][indice]
    }
  })
}

function Relatorios() {
  const [reservasHoje, setReservasHoje] = useState(null)
  const [reservasPendentes, setReservasPendentes] = useState(null)
  const [reservasSemana, setReservasSemana] = useState([])
  const [proximasReservas, setProximasReservas] = useState([])
  const [tarifasQuadras, setTarifasQuadras] = useState([])
  const [carregando, setCarregando] = useState(true)
  const [erroGeral, setErroGeral] = useState('')
  const [avisos, setAvisos] = useState([])
  const [atualizadoEm, setAtualizadoEm] = useState(null)

  const dias = useMemo(() => obterDiasDaSemana(), [])

  const dadosSemana = useMemo(() => {
    return dias.map(dia => {
      const registro = reservasSemana.find(item => Array.isArray(item) && item[0] === dia.chave)
      return { ...dia, quantidade: registro ? Number(registro[1]) || 0 : 0 }
    })
  }, [dias, reservasSemana])

  const totalSemana = useMemo(
    () => dadosSemana.reduce((total, item) => total + item.quantidade, 0),
    [dadosSemana]
  )

  const maiorQuantidade = Math.max(...dadosSemana.map(item => item.quantidade), 1)

  const carregarRelatorios = useCallback(async () => {
    const token = localStorage.getItem('token')
    if (!token) {
      setErroGeral('Sua sessão não foi encontrada. Saia do sistema e faça login novamente.')
      setCarregando(false)
      return
    }

    setCarregando(true)
    setErroGeral('')
    setAvisos([])

    const avisosNovos = []
    const consultas = [
      ['/reservas/dashboard/hoje', setReservasHoje, 'Não foi possível carregar o total de reservas de hoje.'],
      ['/reservas/dashboard/pendentes', setReservasPendentes, 'Não foi possível carregar as reservas pendentes.'],
      ['/reservas/dashboard/semana', setReservasSemana, 'Não foi possível carregar o resumo semanal.'],
      ['/reservas/dashboard/proximas', setProximasReservas, 'Não foi possível carregar as próximas reservas.']
    ]

    await Promise.all(consultas.map(async ([endpoint, atualizar, mensagem]) => {
      try {
        const dados = await requisicao(endpoint, token)
        atualizar(endpoint.includes('semana') || endpoint.includes('proximas')
          ? (Array.isArray(dados) ? dados : [])
          : (dados ?? 0))
      } catch (erro) {
        atualizar(endpoint.includes('semana') || endpoint.includes('proximas') ? [] : null)
        avisosNovos.push(`${mensagem} ${erro.message}`)
      }
    }))

    // Tarifas cadastradas: os arquivos do projeto já utilizam estes três endpoints.
    try {
      const arenas = await requisicao('/arenas', token)
      if (!Array.isArray(arenas)) throw new Error('A API não retornou uma lista de arenas.')

      const quadrasPorArena = await Promise.all(arenas.map(async arena => {
        const quadras = await requisicao(`/quadras/arena/${arena.id}`, token)
        return (Array.isArray(quadras) ? quadras : []).map(quadra => ({
          ...quadra,
          nomeArena: arena.nome || arena.descricao || `Arena ${arena.id}`
        }))
      }))

      const todasQuadras = quadrasPorArena.flat()
      const tarifasPorQuadra = await Promise.all(todasQuadras.map(async quadra => {
        try {
          const tarifas = await requisicao(`/tarifas/quadra/${quadra.id}`, token)
          return (Array.isArray(tarifas) ? tarifas : []).map(tarifa => ({
            ...tarifa,
            nomeQuadra: quadra.descricao || `Quadra ${quadra.id}`,
            nomeArena: quadra.nomeArena
          }))
        } catch (erro) {
          avisosNovos.push(`Não foi possível carregar as tarifas da ${quadra.descricao || `quadra ${quadra.id}`}: ${erro.message}`)
          return []
        }
      }))
      setTarifasQuadras(tarifasPorQuadra.flat())
    } catch (erro) {
      setTarifasQuadras([])
      avisosNovos.push(`Não foi possível carregar a tabela de tarifas: ${erro.message}`)
    }

    setAvisos(avisosNovos)
    setAtualizadoEm(new Date())
    setCarregando(false)
  }, [])

  useEffect(() => {
    carregarRelatorios()
  }, [carregarRelatorios])

  function exportarCSV() {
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
      ...proximasReservas.map(item => [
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
          <p>Acompanhe reservas, movimento semanal e preços cadastrados nas quadras.</p>
          {atualizadoEm && <small>Última atualização: {atualizadoEm.toLocaleString('pt-BR')}</small>}
        </div>
        <div className="acoes-relatorios">
          <button type="button" className="botao-secundario-relatorio" onClick={carregarRelatorios} disabled={carregando}>
            {carregando ? 'Atualizando...' : 'Atualizar dados'}
          </button>
          <button type="button" className="botao-principal-relatorio" onClick={exportarCSV} disabled={carregando}>
            Exportar CSV
          </button>
        </div>
      </header>

      {erroGeral && <div className="mensagem-erro-relatorio">{erroGeral}</div>}
      {avisos.length > 0 && (
        <div className="avisos-relatorio">
          <strong>Algumas informações não puderam ser carregadas:</strong>
          <ul>{avisos.map((aviso, indice) => <li key={indice}>{aviso}</li>)}</ul>
        </div>
      )}

      <div className="indicadores-relatorios">
        <article className="indicador-relatorio">
          <span>Reservas hoje</span>
          <strong>{carregando && reservasHoje === null ? '...' : reservasHoje ?? '--'}</strong>
          <small>Quantidade informada pela API</small>
        </article>
        <article className="indicador-relatorio">
          <span>Reservas pendentes</span>
          <strong>{carregando && reservasPendentes === null ? '...' : reservasPendentes ?? '--'}</strong>
          <small>Reservas aguardando andamento</small>
        </article>
        <article className="indicador-relatorio">
          <span>Reservas na semana</span>
          <strong>{carregando ? '...' : totalSemana}</strong>
          <small>Soma dos registros semanais retornados</small>
        </article>
        <article className="indicador-relatorio">
          <span>Tarifas cadastradas</span>
          <strong>{carregando ? '...' : tarifasQuadras.length}</strong>
          <small>Preços configurados por horário</small>
        </article>
      </div>

      <div className="grade-relatorios">
        <section className="painel-relatorio painel-grafico-relatorio">
          <div className="titulo-painel-relatorio">
            <div><h2>Reservas da semana</h2><p>Segunda-feira a domingo da semana atual</p></div>
            <span className="total-semana-relatorio">{totalSemana} no total</span>
          </div>
          {carregando ? <p className="estado-relatorio">Carregando gráfico...</p> : (
            <div className="grafico-relatorio">
              {dadosSemana.map(item => (
                <div className="coluna-dia-relatorio" key={item.chave}>
                  <strong>{item.quantidade}</strong>
                  <div className="trilho-barra-relatorio">
                    <div className="barra-relatorio" style={{ height: `${item.quantidade ? Math.max(7, (item.quantidade / maiorQuantidade) * 100) : 0}%` }} />
                  </div>
                  <span>{item.nome}</span>
                </div>
              ))}
            </div>
          )}
        </section>

        <section className="painel-relatorio">
          <div className="titulo-painel-relatorio"><div><h2>Próximas reservas</h2><p>Reservas retornadas pelo painel da API</p></div></div>
          {carregando ? <p className="estado-relatorio">Carregando reservas...</p> : proximasReservas.length === 0 ? (
            <p className="estado-relatorio">Nenhuma próxima reserva foi retornada.</p>
          ) : (
            <div className="tabela-responsiva-relatorio">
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
        </section>
      </div>

      <section className="painel-relatorio painel-tarifas-relatorio">
        <div className="titulo-painel-relatorio">
          <div><h2>Tarifas cadastradas</h2><p>Preços configurados para os horários de cada quadra. Não são valores efetivamente recebidos.</p></div>
        </div>
        {carregando ? <p className="estado-relatorio">Carregando tarifas...</p> : tarifasQuadras.length === 0 ? (
          <p className="estado-relatorio">Não há tarifas cadastradas ou a API não retornou esses dados.</p>
        ) : (
          <div className="tabela-responsiva-relatorio">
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

      <p className="nota-relatorios">Observação: a API identificada no projeto fornece os indicadores do dashboard, as próximas reservas e as tarifas cadastradas. Ela não fornece, nos arquivos analisados, um histórico completo com filtro por período nem registros de pagamentos. Por isso, este relatório não calcula faturamento ou receita recebida.</p>
    </section>
  )
}

export default Relatorios
