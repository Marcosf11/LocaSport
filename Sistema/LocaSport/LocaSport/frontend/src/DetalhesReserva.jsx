import { useEffect, useState } from 'react'
import './AcompanhamentoReservas.css'
import { Aviso, Botao, Dialogo, Estados, Status } from './GestaoUI'

import { consultarReserva, dataReserva, horaReserva, moedaReserva, formaPagamento } from './dadosReserva'

const dataHora = valor => valor ? new Date(valor).toLocaleString('pt-BR', { timeZone: 'America/Sao_Paulo', dateStyle: 'short', timeStyle: 'short' }) : '—'

export default function DetalhesReserva({ url, id, fechar, variante }) {
  const [dados, setDados] = useState(null)
  const [erro, setErro] = useState('')
  useEffect(() => {
    const controle = new AbortController()
    consultarReserva(url, `/reservas/painel/${id}/detalhes`, controle.signal)
      .then(setDados).catch(falha => { if (!controle.signal.aborted) setErro(falha.message) })
    return () => controle.abort()
  }, [url, id])

  const grupos = dados && [
    ['Dados do cliente', [['Nome', dados.cliente], ['Telefone', dados.telefone], ['E-mail', dados.email]]],
    ['Dados da reserva', [['Número', dados.id], ['Arena', dados.arena], ['Quadra', dados.quadra],
      ['Modalidade', dados.modalidade], ['Data', dataReserva(dados.data)], ['Início', horaReserva(dados.inicio)],
      ['Fim', horaReserva(dados.fim)], ['Duração', `${dados.duracao} min`],
      ['Criação', dados.criadaEm ? dataHora(dados.criadaEm) : dataReserva(dados.dataCriacao)], ['Status', dados.statusReserva]]],
    ['Dados financeiros', [['Total da locação', moedaReserva(dados.valorTotal)], ['Percentual da taxa', dados.percentualTaxa == null ? null : `${dados.percentualTaxa}%`],
      ['Taxa de reserva', moedaReserva(dados.valorTaxa)], ['Taxa efetivamente paga', moedaReserva(dados.valorPago)],
      ['Restante na arena', moedaReserva(dados.valorRestante)], ['Forma de pagamento', formaPagamento(dados.formaPagamento)],
      ['Status do pagamento', dados.statusPagamento], ['Confirmação', dataHora(dados.confirmacaoPagamento)]]],
    ...(dados.statusReserva?.toLowerCase() === 'cancelada' ? [['Dados do cancelamento', [
      ['Motivo', dados.motivo], ['Cancelamento', dataHora(dados.canceladaEm)], ['Responsável', dados.responsavel],
      ['Origem', dados.origem], ['Direito a estorno', dados.direitoEstorno == null ? null : Number(dados.direitoEstorno) ? 'Sim' : 'Não'],
      ['Status do estorno', dados.statusEstorno], ['Valor estornado', moedaReserva(dados.valorEstornado)],
      ['Data do estorno', dataHora(dados.dataEstorno)], ['Taxa retida', moedaReserva(dados.valorRetido)]
    ]]] : [])
  ]

  if (variante === 'gestao') {
    const secoes = dados && [
      ['Identificação', [['Número', dados.id], ['Criação', dados.criadaEm ? dataHora(dados.criadaEm) : dataReserva(dados.dataCriacao)],
        ['Status', <Status valor={dados.statusReserva} />]]],
      grupos[0],
      ['Arena e quadra', [['Arena', dados.arena], ['Quadra', dados.quadra], ['Modalidade', dados.modalidade]]],
      ['Data e horário', [['Data', dataReserva(dados.data)], ['Início', horaReserva(dados.inicio)],
        ['Fim', horaReserva(dados.fim)], ['Duração', dados.duracao == null ? null : dados.duracao + ' min']]],
      ['Informações financeiras', grupos[2][1].slice(0, 5)],
      ['Pagamento', grupos[2][1].slice(5)],
      ...grupos.slice(3)
    ]
    return <Dialogo titulo={'Reserva #' + id} cancelar={fechar}>
      <div className="reserva-detalhes-gestao">
        <div className="reserva-detalhes-acoes"><Botao variante="secundario" autoFocus onClick={fechar}>Fechar</Botao></div>
        <Aviso erro>{erro}</Aviso>
        <Estados carregando={!secoes && !erro}>
          {secoes && <div className="reserva-detalhes-grade">{secoes.map(([titulo, campos]) =>
            <section key={titulo}><h3>{titulo}</h3><dl>{campos.map(([nome, valor]) =>
              <div key={nome}><dt>{nome}</dt><dd>{valor ?? '—'}</dd></div>)}</dl></section>)}</div>}
        </Estados>
      </div>
    </Dialogo>
  }

  return <div className="fundo-dialogo-reserva" onKeyDown={event => { if (event.key === 'Escape') fechar() }}>
    <section className="dialogo-reserva" role="dialog" aria-modal="true" aria-label="Detalhes da reserva">
      <header><h2>Detalhes da reserva #{id}</h2><button type="button" onClick={fechar}>Fechar</button></header>
      {erro ? <p role="alert">{erro}</p> : !grupos ? <p role="status">Carregando…</p> : grupos.map(([titulo, campos]) => (
        <section key={titulo}><h3>{titulo}</h3><dl>{campos.map(([nome, valor]) =>
          <div key={nome}><dt>{nome}</dt><dd>{valor ?? '—'}</dd></div>)}</dl></section>
      ))}
    </section>
  </div>
}
