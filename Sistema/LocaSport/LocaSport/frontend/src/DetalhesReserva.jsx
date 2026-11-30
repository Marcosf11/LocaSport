import { useEffect, useState } from 'react'
import './AcompanhamentoReservas.css'

import { consultarReserva, dataReserva, horaReserva, moedaReserva, formaPagamento } from './dadosReserva'

const dataHora = valor => valor ? new Date(valor).toLocaleString('pt-BR', { timeZone: 'America/Sao_Paulo', dateStyle: 'short', timeStyle: 'short' }) : '—'

export default function DetalhesReserva({ url, id, fechar }) {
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

