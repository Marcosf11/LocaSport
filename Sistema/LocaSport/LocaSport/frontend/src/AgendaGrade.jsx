import { distribuirEventos, estadosAgenda, horaAgenda, rotuloData } from './agendaDados'

const semana = { weekday: 'short' }
const dataBreve = { day: '2-digit', month: '2-digit' }

function horaDaLinha(minutos) {
  return String(Math.floor(minutos / 60)).padStart(2, '0') + ':00'
}

function intervalosIndisponiveis(eventos, inicio, fim) {
  let cursor = inicio
  const intervalos = []
  for (const evento of eventos) {
    if (evento.inicioMin > cursor) intervalos.push([cursor, evento.inicioMin])
    cursor = Math.max(cursor, evento.fimMin)
  }
  if (cursor < fim) intervalos.push([cursor, fim])
  return intervalos
}

function ColunaAgenda({ coluna, inicio, fim, abrirEvento }) {
  const indisponiveis = intervalosIndisponiveis(coluna.eventos, inicio, fim)
  return <svg className="agenda-trilha" width="100%" height={fim - inicio} aria-label="Horários" role="group">
    {indisponiveis.map(([de, ate]) => <foreignObject key={de} x="0" y={de - inicio} width="100%" height={ate - de}>
      <div className={'agenda-lacuna' + (coluna.interditada ? ' agenda-interditado' : '')}>
        {coluna.eventos.length > 0 && ate - de >= 24 && <span>{estadosAgenda[coluna.interditada ? 'interditado' : 'indisponivel']}</span>}
      </div>
    </foreignObject>)}
    {distribuirEventos(coluna.eventos).map((evento, indice) => {
      const horario = horaAgenda(evento.inicio) + '–' + horaAgenda(evento.fim)
      const tipo = estadosAgenda[evento.tipo] || estadosAgenda.indisponivel
      const rotulo = [tipo, horario, evento.status, evento.descricao].filter(Boolean).join(' · ')
      const classe = 'agenda-evento agenda-' + evento.tipo + (evento.fimMin - evento.inicioMin < 38 ? ' agenda-evento-curto' : '')
      const conteudo = <><span>{tipo}</span><small>{horario}{evento.status && ' · ' + evento.status}</small>
        {evento.descricao && <small>{evento.descricao}</small>}</>
      return <foreignObject key={indice} x={(evento.faixa * 100 / evento.totalFaixas) + '%'}
        width={(100 / evento.totalFaixas) + '%'} y={evento.inicioMin - inicio} height={evento.fimMin - evento.inicioMin}>
        {evento.tipo === 'reservado' || evento.tipo === 'bloqueado'
          ? <button type="button" className={classe} title={rotulo} aria-label={rotulo}
            onClick={() => abrirEvento({ evento, coluna })}>{conteudo}</button>
          : <div className={classe} title={rotulo}>{conteudo}</div>}
      </foreignObject>
    })}
  </svg>
}

export default function AgendaGrade({ colunas, modo, hoje, abrirEvento }) {
  let menor = 1440
  let maior = 0
  for (const coluna of colunas) {
    for (const evento of coluna.eventos) {
      menor = Math.min(menor, evento.inicioMin)
      maior = Math.max(maior, evento.fimMin)
    }
  }
  if (maior === 0) {
    const interditadas = [...new Set(colunas.filter(coluna => coluna.interditada).map(coluna => coluna.quadra.nome))]
    return <div className="agenda-vazia">
      <strong>Sem horários para exibir</strong>
      <p>Este período não tem horários livres, reservas ou bloqueios retornados pela agenda.</p>
      {interditadas.length > 0 && <p>Quadras interditadas: {interditadas.join(', ')}.</p>}
    </div>
  }

  const inicio = Math.floor(menor / 60) * 60
  const fim = Math.ceil(maior / 60) * 60
  const grupos = []
  if (modo === 'quadras') {
    for (const coluna of colunas) {
      const ultimo = grupos.at(-1)
      if (ultimo?.id === coluna.quadra.arenaId) ultimo.tamanho += 1
      else grupos.push({ id: coluna.quadra.arenaId, nome: coluna.quadra.arena, tamanho: 1 })
    }
  }

  return <div className="agenda-rolagem" tabIndex={0} role="region" aria-label="Grade de horários">
    <table className={'agenda-grade agenda-modo-' + modo} aria-label="Calendário de horários">
      {grupos.length > 0 && <colgroup span="1" />}
      {grupos.map(grupo => <colgroup key={grupo.id} span={grupo.tamanho} />)}
      <thead>
        {grupos.length > 0 && <tr className="agenda-grupos">
          <th className="agenda-canto" aria-label="Horários" />
          {grupos.map(grupo => <th key={grupo.id} scope="colgroup" colSpan={grupo.tamanho}>{grupo.nome}</th>)}
        </tr>}
        <tr className="agenda-colunas">
          <th className="agenda-canto" scope="col">Hora</th>
          {colunas.map(coluna => <th key={coluna.chave} scope="col" aria-current={modo !== 'quadras' && coluna.dia === hoje ? 'date' : undefined}>
            {modo === 'quadras' ? <><strong>{coluna.quadra.nome}</strong><small>{coluna.quadra.arena}</small></> :
              <><small>{rotuloData(coluna.dia, semana)}</small><strong>{rotuloData(coluna.dia, dataBreve)}</strong></>}
            {coluna.interditada ? <span className="agenda-anotacao agenda-interditado">Interditada</span> :
              !coluna.eventos.length && <span className="agenda-anotacao agenda-indisponivel">Sem horários</span>}
          </th>)}
        </tr>
      </thead>
      <tbody><tr>
        <td className="agenda-horas">{Array.from({ length: (fim - inicio) / 60 }, (_, i) =>
          <div key={i}>{horaDaLinha(inicio + i * 60)}</div>)}</td>
        {colunas.map(coluna => <td key={coluna.chave}>
          <ColunaAgenda {...{ coluna, inicio, fim, abrirEvento }} />
        </td>)}
      </tr></tbody>
    </table>
  </div>
}
