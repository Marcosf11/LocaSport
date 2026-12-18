import { useEffect, useState } from 'react'
import { requisicaoConta } from './auth'
import { Aviso, Botao, Campo, Confirmacao, Dialogo, Status } from './GestaoUI'
import CadastroAdministrador from './CadastroAdministrador'
import { moedaReserva } from './dadosReserva'
import './SuperAdmin.css'

const contas = '/api/superadmin/administradores'
const pagamentos = '/api/superadmin/pagamentos'

function useDados(rota) {
  const [versao, atualizar] = useState(0)
  const [consulta, definir] = useState({})
  useEffect(() => {
    const controle = new AbortController()
    const concluir = resultado => {
      if (!controle.signal.aborted) definir({ rota, versao, ...resultado })
    }
    requisicaoConta(rota, { signal: controle.signal })
      .then(dados => concluir({ dados })).catch(e => concluir({ erro: e.message }))
    return () => controle.abort()
  }, [rota, versao])
  const atual = consulta.rota === rota && consulta.versao === versao
  const recarregar = () => atualizar(v => v + 1)
  const aviso = !atual ? <p role="status">Carregando…</p> : consulta.erro &&
    <Aviso erro>{consulta.erro} <Botao onClick={recarregar}>Tentar novamente</Botao></Aviso>
  return { dados: atual ? consulta.dados : null, aviso, recarregar }
}

function useOperacao(recarregar) {
  const [pedido, pedir] = useState(null)
  const [ocupado, bloquear] = useState(false)
  const [resultado, informar] = useState(null)
  async function executar({ rota, dados, concluir }) {
    if (ocupado) return
    pedir(null)
    bloquear(true)
    informar(null)
    try {
      await requisicaoConta(rota, dados ? { method: 'PUT', body: JSON.stringify(dados) } : { method: 'PATCH' })
      concluir?.()
      informar({ texto: 'Alterações salvas.' })
      recarregar()
    } catch (e) {
      informar({ erro: true, texto: e.message })
    } finally {
      bloquear(false)
    }
  }
  const aviso = <>
    {pedido && <Confirmacao titulo={pedido.titulo} mensagem={pedido.mensagem}
      confirmar={() => executar(pedido)} cancelar={() => pedir(null)} />}
    {resultado && <Aviso erro={resultado.erro}>{resultado.texto}</Aviso>}
  </>
  return { pedir, executar, ocupado, aviso, limpar: () => informar(null) }
}

export function Administradores({ vincular }) {
  const lista = useDados(contas)
  const op = useOperacao(lista.recarregar)
  const [cadastro, cadastrar] = useState(false)
  const [edicao, editar] = useState(null)
  if (cadastro) return <CadastroAdministrador onVoltar={() => { cadastrar(false); lista.recarregar() }} />
  return <section className="gestao plataforma">
    <header><h1>Administradores</h1><div className="gestao-acoes">
      <Botao variante="secundario" onClick={vincular}>Gerenciar vínculos</Botao>
      <Botao onClick={() => cadastrar(true)}>Cadastrar administrador</Botao>
    </div></header>
    {lista.aviso}{!edicao && op.aviso}
    {lista.dados?.length === 0 && <p>Nenhum administrador cadastrado.</p>}
    {lista.dados?.map(a => <article key={a.id}>
      <div><strong>{a.nome}</strong><p>{a.email} · {a.telefone || 'Sem telefone'}</p></div>
      <Status valor={a.ativo ? 'Ativo' : 'Inativo'} />
      <div className="gestao-acoes">
        <Botao variante="secundario" disabled={op.ocupado} onClick={() => { op.limpar(); editar(a) }}>Editar</Botao>
        <Botao variante={a.ativo ? 'perigo' : 'primario'} disabled={op.ocupado} onClick={() => op.pedir({
          titulo: a.ativo ? 'Desativar administrador?' : 'Reativar administrador?',
          mensagem: a.nome + (a.ativo ? ' perderá o acesso. As arenas permanecerão vinculadas.' : ' poderá entrar novamente nas arenas vinculadas.'),
          rota: contas + '/' + a.id + (a.ativo ? '/desativar' : '/reativar')
        })}>{a.ativo ? 'Desativar' : 'Reativar'}</Botao>
      </div>
    </article>)}
    {edicao && <Dialogo titulo="Editar administrador" cancelar={() => !op.ocupado && editar(null)}>
      <form onSubmit={e => {
        e.preventDefault()
        op.executar({ rota: contas + '/' + edicao.id, dados: Object.fromEntries(new FormData(e.currentTarget)), concluir: () => editar(null) })
      }}>
        <Campo rotulo="Nome"><input name="nome" defaultValue={edicao.nome} required minLength={3} maxLength={255} /></Campo>
        <Campo rotulo="E-mail"><input type="email" name="email" defaultValue={edicao.email} required /></Campo>
        <Campo rotulo="Telefone com DDD"><input type="tel" name="telefone" defaultValue={edicao.telefone} /></Campo>
        {op.aviso}
        <Botao type="submit" disabled={op.ocupado}>Salvar alterações</Botao>
      </form>
    </Dialogo>}
  </section>
}

export function Responsaveis() {
  const arenas = useDados('/arenas/vinculos')
  const lista = useDados(contas)
  const op = useOperacao(arenas.recarregar)
  return <section className="gestao plataforma">
    <h1>Gestão de arenas</h1>
    <p>Escolha um administrador ativo para cada arena. A transferência substitui o responsável anterior.</p>
    {arenas.aviso}{lista.aviso}{op.aviso}
    {arenas.dados?.length === 0 && <p>Nenhuma arena cadastrada.</p>}
    {lista.dados && arenas.dados?.map(a => {
      const atual = lista.dados.find(g => g.id === a.administradorId)
      const ativa = a.situacao === 'Ativa'
      return <article key={a.id}>
        <div><strong>{a.nome}</strong> <Status valor={a.situacao} />
          <p>{atual ? atual.nome + ' · ' + atual.email + (atual.ativo ? '' : ' (inativo)') : 'Sem responsável'}</p>
        </div>
        <form className="gestao-acoes" onSubmit={e => {
          e.preventDefault()
          const destino = lista.dados.find(g => g.id === Number(e.currentTarget.elements.gestor.value))
          op.pedir({ titulo: 'Alterar responsável?', mensagem: a.nome + ' passará para ' + destino.nome + ' (' + destino.email + ').',
            rota: '/arenas/' + a.id + '/responsavel', dados: { administradorId: destino.id, anterior: a.administradorId } })
        }}>
          <Campo rotulo="Novo responsável"><select name="gestor" required defaultValue="">
            <option value="">Selecione</option>
            {lista.dados.filter(g => g.ativo && g.id !== a.administradorId).map(g =>
              <option key={g.id} value={g.id}>{g.nome} · {g.email}</option>)}
          </select></Campo>
          <Botao type="submit" disabled={op.ocupado}>Vincular</Botao>
          <Botao variante={ativa ? 'perigo' : 'secundario'} disabled={op.ocupado} onClick={() => op.pedir({
            titulo: ativa ? 'Suspender arena?' : 'Reativar arena?',
            mensagem: a.nome + (ativa ? ' deixará de aceitar novas reservas. As existentes serão preservadas.' : ' voltará a aceitar reservas nas quadras disponíveis.'),
            rota: '/arenas/' + a.id + (ativa ? '/suspender' : '/reativar')
          })}>{ativa ? 'Suspender' : 'Reativar'}</Botao>
        </form>
      </article>
    })}
  </section>
}

function DetalhePagamento({ id, fechar }) {
  const { dados: p, aviso } = useDados(pagamentos + '/' + id)
  return <Dialogo titulo={'Pagamento nº ' + id} cancelar={fechar}>
    {aviso}
    {p && <>
      <p>{p.arena} · {p.quadra} · Reserva nº {p.reservaId}</p>
      <p>{p.metodo} · {p.situacao}</p>
      <p>Locação {moedaReserva(p.locacao)} · Taxa {moedaReserva(p.taxa)}</p>
      <p>Criação (UTC) {p.criado || '—'}</p>
      <p>Confirmação (UTC) {p.confirmado || '—'}</p>
      <p>Estorno (UTC) {p.estornado || (Number(p.estornoPendente) ? 'Solicitado' : '—')}</p>
    </>}
    <Botao onClick={fechar}>Fechar</Botao>
  </Dialogo>
}

export function Pagamentos() {
  const [filtros, filtrar] = useState('')
  const [pagina, navegar] = useState(0)
  const [id, selecionar] = useState(null)
  const arenas = useDados('/arenas/vinculos')
  const { dados, aviso } = useDados(pagamentos + '?pagina=' + pagina + '&' + filtros)
  return <section className="gestao plataforma">
    <h1>Pagamentos</h1>
    <form className="gestao-acoes" onSubmit={e => {
      e.preventDefault()
      const params = new URLSearchParams(new FormData(e.currentTarget))
      for (const chave of [...params.keys()]) if (!params.get(chave)) params.delete(chave)
      navegar(0)
      filtrar(params.toString())
    }}>
      <Campo rotulo="Arena"><select name="arena"><option value="">Todas</option>
        {arenas.dados?.map(a => <option key={a.id} value={a.id}>{a.nome}</option>)}</select></Campo>
      <Campo rotulo="Situação"><select name="status"><option value="">Todas</option>
        {['Aprovado','Pendente','Recusado','Expirado','Estornado','Excedente','Em revisão','Simulado'].map(s => <option key={s}>{s}</option>)}
      </select></Campo>
      <Campo rotulo="Criação de (UTC)"><input type="date" name="inicio" /></Campo>
      <Campo rotulo="Até (UTC)"><input type="date" name="fim" /></Campo>
      <Botao type="submit">Filtrar</Botao>
    </form>
    {arenas.aviso}{aviso}
    {dados && <>
      <h2>{dados.resumo.total} registros</h2>
      <p>Taxas recebidas {moedaReserva(dados.resumo.recebidas)} · Estornadas {moedaReserva(dados.resumo.estornadas)}</p>
      <p>Os totais excluem simulações, excedentes e valores em revisão.</p>
      {dados.itens.map(p => <article key={p.id}>
        <div><strong>#{p.id} · {p.arena}</strong><p>{p.quadra} · Reserva nº {p.reservaId}</p></div>
        <span>{p.metodo} · {p.situacao}</span><strong>{moedaReserva(p.taxa)}</strong>
        <Botao variante="secundario" onClick={() => selecionar(p.id)}>Detalhes</Botao>
      </article>)}
      <div className="gestao-acoes">
        <Botao disabled={!pagina} onClick={() => navegar(pagina - 1)}>Anterior</Botao>
        <span>Página {pagina + 1}</span>
        <Botao disabled={(pagina + 1) * 25 >= dados.resumo.total} onClick={() => navegar(pagina + 1)}>Próxima</Botao>
      </div>
    </>}
    {id && <DetalhePagamento id={id} fechar={() => selecionar(null)} />}
  </section>
}

export function ResumoGlobal() {
  const { dados, aviso } = useDados('/api/superadmin/dashboard')
  const contas = dados?.administradores
  return <section className="gestao plataforma resumo-global">
    <header><h1>Plataforma</h1><span>Todas as arenas · Todo o período</span></header>
    {aviso}
    {dados && <div className="visao-indicadores">
      <article className="visao-card"><h2>Administradores</h2><strong>{contas.total}</strong>
        <p>{contas.ativos} ativos · {contas.total - contas.ativos} inativos</p></article>
      <article className="visao-card"><h2>Reservas</h2><strong>{dados.reservas.total}</strong>
        <p>{dados.reservas.confirmadas} confirmadas · {dados.reservas.canceladas} canceladas</p></article>
      <article className="visao-card"><h2>Taxas recebidas</h2><strong>{moedaReserva(dados.financeiro.recebidas)}</strong>
        <p>Antes de estornos</p></article>
      <article className="visao-card"><h2>Taxas estornadas</h2><strong>{moedaReserva(dados.financeiro.estornadas)}</strong>
        <p>Estornos confirmados</p></article>
    </div>}
  </section>
}
