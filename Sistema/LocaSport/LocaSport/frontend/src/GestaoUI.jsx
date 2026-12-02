import { useEffect, useId, useRef } from 'react'
import './GestaoUI.css'

export function Botao({ variante = 'primario', className = '', type = 'button', ...props }) {
  return <button type={type} className={'gestao-botao ' + variante + ' ' + className} {...props} />
}
export function Progresso({ etapas, atual }) {
  return <ol className="gestao-progresso" aria-label="Etapas do cadastro">
    {etapas.map((nome, i) => <li key={nome} aria-current={i === atual ? 'step' : undefined} className={i < atual ? 'concluida' : ''}>
      <span>{i < atual ? '✓' : i + 1}</span>{nome}
    </li>)}
  </ol>
}
export function Abas({ itens, atual, selecionar }) {
  return <nav className="gestao-abas" aria-label="Seções">
    {itens.map(item => <Botao key={item} variante="secundario" aria-pressed={item === atual}
      onClick={() => selecionar(item)}>{item}</Botao>)}
  </nav>
}
export function Status({ valor }) {
  const texto = valor?.trim()
  const estado = texto?.toLowerCase()
  const tipo = /^ativ[ao]$/.test(estado) ? 'ativo' :
    /^inativ[ao]$/.test(estado) ? 'inativo' : /^interditad[ao]$/.test(estado) ? 'interditado' : undefined
  return <span className="gestao-status" data-status={tipo}>{texto || 'Não informado'}</span>
}
export function Aviso({ erro = false, children }) {
  return children ? <p className={'gestao-aviso' + (erro ? ' erro' : '')} role={erro ? 'alert' : 'status'}>{children}</p> : null
}
export function Campo({ rotulo, children }) {
  return <label className="gestao-campo"><span>{rotulo}</span>{children}</label>
}
export function Dica({ rotulo, children }) {
  const id = useId()
  return <span className="gestao-dica">
    <button type="button" aria-label={rotulo} aria-describedby={id}>?</button>
    <span id={id} role="tooltip">{children}</span>
  </span>
}
export function Dialogo({ titulo, cancelar, children }) {
  const dialogo = useRef(null)
  const id = useId()
  useEffect(() => {
    const elemento = dialogo.current
    elemento.showModal()
    return () => elemento.close()
  }, [])
  return <dialog ref={dialogo} className="gestao-dialogo" aria-labelledby={id}
    onCancel={evento => { evento.preventDefault(); cancelar() }}>
    <h2 id={id}>{titulo}</h2>{children}
  </dialog>
}
export function Confirmacao({ titulo, mensagem, rotulo = 'Confirmar', cancelar, confirmar, destrutivo = true }) {
  return <Dialogo titulo={titulo} cancelar={cancelar}>
    <p>{mensagem}</p>
    <div className="gestao-acoes"><Botao variante="secundario" autoFocus onClick={cancelar}>Voltar</Botao>
      <Botao variante={destrutivo ? 'perigo' : 'primario'} onClick={confirmar}>{rotulo}</Botao></div>
  </Dialogo>
}
export function Estados({ carregando, vazio, children }) {
  if (carregando) return <div className="gestao-skeleton" role="status" aria-label="Carregando"><i /><i /><i /></div>
  return vazio ? <p className="gestao-vazio" role="status">{vazio}</p> : children
}
export function Paginacao({ pagina, total, porPagina, navegar }) {
  const paginas = Math.ceil(total / porPagina)
  return paginas > 1 && <nav className="gestao-acoes" aria-label="Paginação">
    <Botao variante="secundario" disabled={pagina <= 1} onClick={() => navegar(pagina - 1)}>Anterior</Botao>
    <span>Página {pagina} de {paginas}</span>
    <Botao variante="secundario" disabled={pagina >= paginas} onClick={() => navegar(pagina + 1)}>Próxima</Botao>
  </nav>
}
