import { Confirmacao } from './GestaoUI'
import { useEffect, useRef, useState } from 'react'
import './Configuracoes.css'
import { alterarMinhaSenha, atualizarMinhaConta, atualizarUsuarioSalvo, buscarMinhaConta, emailValido } from './auth'
import { alteracoesPessoais, dadosPessoais, formatarTelefone, iniciais, requisitosSenha, senhaDentroDoLimite, telefoneValido } from './dadosConta'
import { consultarCep } from './viaCep'

const camposPessoais = [
  ['nome', 'Nome completo', 255, 'name'],
  ['email', 'E-mail', 254, 'email'],
  ['telefone', 'Telefone', 15, 'tel'],
]
const camposEndereco = [
  ['cep', 'CEP', 9, 'postal-code'],
  ['logradouro', 'Logradouro', 150, 'address-line1'],
  ['numero', 'Número', 20, 'off'],
  ['complemento', 'Complemento', 100, 'address-line2'],
  ['bairro', 'Bairro', 100, 'address-level3'],
  ['cidade', 'Cidade', 100, 'address-level2'],
  ['uf', 'Estado', 2, 'address-level1'],
]
const estados = 'AC AL AP AM BA CE DF ES GO MA MT MS MG PA PB PR PE PI RJ RN RS RO RR SC SP SE TO'.split(' ')
const senhasIniciais = { senhaAtual: '', novaSenha: '', confirmarSenha: '' }
const camposSenha = [
  ['senhaAtual', 'Senha atual', 'current-password'],
  ['novaSenha', 'Nova senha', 'new-password'],
  ['confirmarSenha', 'Confirmar nova senha', 'new-password'],
]
const icones = {
  pessoa: 'M20 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2 M16 7a4 4 0 1 1-8 0 4 4 0 0 1 8 0',
  endereco: 'M20 10c0 5-8 11-8 11S4 15 4 10a8 8 0 1 1 16 0Z M15 10a3 3 0 1 1-6 0 3 3 0 0 1 6 0',
  seguranca: 'M12 22s8-4 8-11V5l-8-3-8 3v6c0 7 8 11 8 11Z M9 12l2 2 4-4',
  olho: 'M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12Z M15 12a3 3 0 1 1-6 0 3 3 0 0 1 6 0',
  oculto: 'M3 3l18 18 M10 5a10 10 0 0 1 2 0c6 0 10 7 10 7a21 21 0 0 1-3 4 M6 6c-2 2-4 6-4 6s4 7 10 7a9 9 0 0 0 4-1',
}

function Icone({ nome }) {
  return <svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor"
    strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d={icones[nome]} /></svg>
}

function formatarCep(valor) {
  const digitos = valor.replace(/\D/g, '').slice(0, 8)
  return digitos.length > 5 ? digitos.slice(0, 5) + '-' + digitos.slice(5) : digitos
}

function enderecoDaConta(conta) {
  const endereco = conta.endereco ?? {}
  return Object.fromEntries(camposEndereco.map(([campo]) =>
    [campo, campo === 'cep' ? formatarCep(endereco.cep ?? '') : endereco[campo] ?? '']))
}

function Aviso({ aviso }) {
  return aviso && <p className={'config-aviso ' + aviso.tipo} role={aviso.tipo === 'erro' ? 'alert' : 'status'}>{aviso.texto}</p>
}

function Secao({ id, icone, titulo, descricao, children }) {
  return <section id={id} className="config-card" aria-labelledby={id + '-titulo'}>
    <header className="config-card-topo">
      <span className="config-icone"><Icone nome={icone} /></span>
      <div><h2 id={id + '-titulo'}>{titulo}</h2><p>{descricao}</p></div>
    </header>
    {children}
  </section>
}

function Rodape({ aviso, bloqueado, salvando, titulo = 'Salvar alterações' }) {
  return <footer className="config-rodape">
    <Aviso aviso={aviso} />
    <button type="submit" className="config-botao" disabled={bloqueado}>
      {salvando ? 'Salvando…' : titulo}
    </button>
  </footer>
}

export default function Configuracoes({ usuario, onUsuarioAtualizado, onSenhaAlterada, edicaoContaRef }) {
  const [conta, setConta] = useState(null)
  const [dados, setDados] = useState(() => dadosPessoais({}))
  const [endereco, setEndereco] = useState(() => enderecoDaConta({}))
  const [senhas, setSenhas] = useState(senhasIniciais)
  const [visiveis, setVisiveis] = useState({})
  const [carregando, setCarregando] = useState(true)
  const [tentativa, setTentativa] = useState(0)
  const [confirmarSenha, setConfirmarSenha] = useState(false)
  const [ocupado, setOcupado] = useState('')
  const [avisos, setAvisos] = useState({})
  const [buscandoCep, setBuscandoCep] = useState(false)
  const consultaCep = useRef(null)
  const envio = useRef(false)

  useEffect(() => {
    let ativa = true
    buscarMinhaConta().then((resposta) => {
      if (!ativa) return
      setConta(resposta)
      setDados(dadosPessoais(resposta))
      setEndereco(enderecoDaConta(resposta))
    }).catch((erro) => {
      if (ativa) setAvisos({ conta: { tipo: 'erro', texto: erro.message } })
    }).finally(() => { if (ativa) setCarregando(false) })
    return () => { ativa = false; consultaCep.current?.abort() }
  }, [usuario.id, tentativa])

  const alteracoes = conta ? alteracoesPessoais(dados, dadosPessoais(conta)) : {}
  const dadosAlterados = Object.keys(alteracoes).length > 0
  const nomeValido = dados.nome.trim().length >= 3 && dados.nome.trim().length <= 255
  const emailCorreto = emailValido(dados.email.trim()) && dados.email.trim().length <= 254
  const telefoneCorreto = alteracoes.telefone === undefined || telefoneValido(dados.telefone)
  const dadosValidos = nomeValido && emailCorreto && telefoneCorreto
  const enderecoLimpo = Object.fromEntries(Object.entries(endereco).map(([campo, valor]) => [campo, valor.trim()]))
  const enderecoAlterado = !!conta && Object.keys(endereco).some((campo) => enderecoLimpo[campo] !== enderecoDaConta(conta)[campo].trim())
  const cepValido = /^\d{5}-\d{3}$/.test(enderecoLimpo.cep)
  const enderecoValido = Object.values(enderecoLimpo).every((valor) => !valor) ||
    (cepValido && estados.includes(enderecoLimpo.uf) &&
      camposEndereco.every(([campo, , max]) => !Array.from(enderecoLimpo[campo]).some((letra) => {
        const codigo = letra.charCodeAt(0)
        return codigo < 32 || (codigo >= 127 && codigo <= 159)
      }) &&
        enderecoLimpo[campo].length <= max && (campo === 'complemento' || enderecoLimpo[campo])))
  const requisitos = requisitosSenha(senhas.novaSenha)
  const senhaAlterada = Object.values(senhas).some(Boolean)
  const senhaNoLimite = senhaDentroDoLimite(senhas.novaSenha)
  const senhaValida = senhas.senhaAtual.trim() && senhaNoLimite && requisitos.every(([, valido]) => valido) &&
    senhas.novaSenha === senhas.confirmarSenha && senhas.senhaAtual !== senhas.novaSenha
  const pendente = dadosAlterados || enderecoAlterado || senhaAlterada

  useEffect(() => {
    edicaoContaRef.current = { pendente, salvando: !!ocupado }
    return () => { edicaoContaRef.current = { pendente: false, salvando: false } }
  }, [edicaoContaRef, pendente, ocupado])

  useEffect(() => {
    if (!pendente && !ocupado) return
    function confirmarSaida(evento) {
      evento.preventDefault()
      evento.returnValue = ''
    }
    window.addEventListener('beforeunload', confirmarSaida)
    return () => window.removeEventListener('beforeunload', confirmarSaida)
  }, [pendente, ocupado])

  function avisar(secao, tipo, texto) {
    setAvisos((atuais) => ({ ...atuais, [secao]: texto ? { tipo, texto } : null }))
  }

  async function buscarEndereco() {
    if (!cepValido || consultaCep.current || envio.current) return
    const consulta = new AbortController()
    consultaCep.current = consulta
    const limite = window.setTimeout(() => {
      if (consultaCep.current !== consulta) return
      consulta.abort()
      consultaCep.current = null
      setBuscandoCep(false)
      avisar('endereco', 'erro', 'A consulta demorou para responder. Tente novamente ou preencha o endereço manualmente.')
    }, 10000)
    setBuscandoCep(true)
    avisar('endereco', null, '')
    try {
      const resultado = await consultarCep(enderecoLimpo.cep.replace('-', ''), consulta.signal)
      if (!consulta.signal.aborted) {
        setEndereco((atual) => ({
          ...atual, logradouro: resultado.logradouro || '', bairro: resultado.bairro || '',
          cidade: resultado.localidade || '', uf: resultado.uf || '',
        }))
        avisar('endereco', 'sucesso', 'CEP encontrado. Confira e complemente o endereço.')
      }
    } catch (erro) {
      if (!consulta.signal.aborted) avisar('endereco', 'erro', erro.message + ' Você pode preencher o endereço manualmente.')
    } finally {
      window.clearTimeout(limite)
      if (consultaCep.current === consulta) {
        consultaCep.current = null
        setBuscandoCep(false)
      }
    }
  }

  async function salvar(evento, secao, confirmado = false) {
    evento?.preventDefault()
    if (envio.current || consultaCep.current || !conta) return
    if (secao === 'pessoal' && (!dadosAlterados || !dadosValidos)) return
    if (secao === 'endereco' && (!enderecoAlterado || !enderecoValido || consultaCep.current)) return
    if (secao === 'senha' && !senhaValida) return
    if (secao === 'senha' && !confirmado && (dadosAlterados || enderecoAlterado)) {
      setConfirmarSenha(true)
      return
    }

    envio.current = true
    setOcupado(secao)
    avisar(secao, null, '')
    try {
      if (secao === 'senha') {
        await alterarMinhaSenha(senhas)
        setSenhas(senhasIniciais)
        setVisiveis({})
        onSenhaAlterada()
        return
      }

      const atualizada = await atualizarMinhaConta(secao === 'pessoal' ? alteracoes : { endereco: enderecoLimpo })
      // Mantém o rascunho da outra seção quando o servidor devolve a conta completa.
      if (secao === 'pessoal' || !dadosAlterados) setDados(dadosPessoais(atualizada))
      if (secao === 'endereco' || !enderecoAlterado) setEndereco(enderecoDaConta(atualizada))
      setConta(atualizada)
      if (secao === 'pessoal') {
        onUsuarioAtualizado?.({ ...usuario, nome: atualizada.nome })
        atualizarUsuarioSalvo({ nome: atualizada.nome })
      }
      avisar(secao, 'sucesso', secao === 'pessoal' ? 'Dados pessoais atualizados.' : 'Endereço atualizado.')
    } catch (erro) {
      avisar(secao, 'erro', erro.message)
      if (secao === 'senha') {
        setSenhas(senhasIniciais)
        setVisiveis({})
      }
    } finally {
      envio.current = false
      setOcupado('')
    }
  }

  const bloqueado = !conta || !!ocupado || buscandoCep
  const nome = conta?.nome ?? usuario.nome
  return <div className="configuracoes">
    {confirmarSenha && <Confirmacao titulo="Alterar senha?" rotulo="Alterar senha" destrutivo={false}
      mensagem="A sessão será encerrada e as outras alterações não salvas serão descartadas."
      cancelar={() => setConfirmarSenha(false)} confirmar={() => { setConfirmarSenha(false); salvar(null, 'senha', true) }} />}
    <h1>Minha conta</h1>
    <header className="config-identidade">
      <span className="config-avatar" aria-hidden="true">{iniciais(nome)}</span>
      <div className="config-identidade-texto"><h2>{nome}</h2>{conta?.email && <p>{conta.email}</p>}</div>
      {(conta?.perfil ?? usuario.perfil) && <span className="config-perfil">{conta?.perfil ?? usuario.perfil}</span>}
    </header>

    {carregando && <p role="status" className="config-carregando">Carregando dados da conta…</p>}
    {avisos.conta && <div className="config-falha">
      <Aviso aviso={avisos.conta} />
      <button type="button" className="config-secundario" onClick={() => {
        setAvisos({}); setCarregando(true); setTentativa((valor) => valor + 1)
      }}>Tentar novamente</button>
    </div>}

    <div className="config-grade">
      <Secao id="config-pessoal" titulo="Dados pessoais" icone="pessoa" descricao="Atualize seu nome e seus contatos.">
        <form onSubmit={(evento) => salvar(evento, 'pessoal')} noValidate>
          <fieldset disabled={bloqueado}>
            {camposPessoais.map(([campo, titulo, max, complete]) => <label key={campo} className="config-campo">
              <span>{titulo}{campo === 'telefone' && <small> · opcional</small>}</span>
              <input value={dados[campo]} maxLength={max} autoComplete={complete}
                type={campo === 'email' ? 'email' : campo === 'telefone' ? 'tel' : 'text'}
                aria-invalid={campo === 'telefone' ? !telefoneCorreto : undefined}
                onChange={(evento) => {
                  const valor = evento.target.value
                  setDados({ ...dados, [campo]: campo === 'telefone' ? formatarTelefone(valor) : valor })
                  avisar('pessoal', null, '')
                }} />
            </label>)}
            {dadosAlterados && !dadosValidos && <p className="config-ajuda">
              {!nomeValido ? 'Informe um nome de pelo menos 3 caracteres.' :
                !emailCorreto ? 'Informe um e-mail válido.' : 'Informe um telefone brasileiro válido com DDD.'}
            </p>}
            <Rodape aviso={avisos.pessoal} salvando={ocupado === 'pessoal'}
              bloqueado={bloqueado || !dadosAlterados || !dadosValidos} />
          </fieldset>
        </form>
      </Secao>

      <Secao id="config-endereco" titulo="Endereço" icone="endereco" descricao="Gerencie o endereço da sua conta.">
        <form onSubmit={(evento) => salvar(evento, 'endereco')} noValidate>
          <fieldset disabled={bloqueado || buscandoCep}>
            <div className="config-campos-endereco">
              {camposEndereco.map(([campo, titulo, max, complete]) => <div key={campo} className={'config-campo-endereco campo-' + campo}>
                <label className="config-campo" htmlFor={'conta-' + campo}>
                  <span>{titulo}{campo === 'complemento' && <small> · opcional</small>}</span>
                </label>
                <div className={campo === 'cep' ? 'config-consulta' : undefined}>
                  {campo === 'uf' ? <select id="conta-uf" autoComplete={complete} value={endereco.uf} onChange={(evento) => {
                    setEndereco({ ...endereco, uf: evento.target.value }); avisar('endereco', null, '')
                  }}>
                    <option value="">Selecione a UF</option>
                    {estados.map((uf) => <option key={uf}>{uf}</option>)}
                  </select> : <input id={'conta-' + campo} value={endereco[campo]} maxLength={max}
                    autoComplete={complete} inputMode={campo === 'cep' ? 'numeric' : undefined}
                    onChange={(evento) => {
                      const valor = evento.target.value
                      setEndereco({ ...endereco, [campo]: campo === 'cep' ? formatarCep(valor) : valor })
                      avisar('endereco', null, '')
                    }} />}
                  {campo === 'cep' && <button type="button" className="config-secundario" disabled={!cepValido || buscandoCep}
                    onClick={buscarEndereco}>{buscandoCep ? 'Consultando…' : 'Buscar CEP'}</button>}
                </div>
              </div>)}
            </div>
            {enderecoAlterado && !enderecoValido && <p className="config-ajuda">Preencha os campos do endereço e informe um CEP válido.</p>}
            <Rodape aviso={avisos.endereco} salvando={ocupado === 'endereco'}
              bloqueado={bloqueado || buscandoCep || !enderecoAlterado || !enderecoValido} titulo="Salvar endereço" />
          </fieldset>
        </form>
      </Secao>

      <Secao id="config-seguranca" titulo="Segurança" icone="seguranca" descricao="Ao trocar a senha, você precisará entrar novamente.">
        <form onSubmit={(evento) => salvar(evento, 'senha')}>
          <fieldset disabled={bloqueado}>
            <div className="config-campos-senha">
              {camposSenha.map(([campo, titulo, complete]) => <div className="config-campo" key={campo}>
                <label htmlFor={'conta-' + campo}>{titulo}</label>
                <div className="config-senha-input">
                  <input id={'conta-' + campo} value={senhas[campo]} autoComplete={complete}
                    type={visiveis[campo] ? 'text' : 'password'} maxLength={72}
                    onChange={(evento) => { setSenhas({ ...senhas, [campo]: evento.target.value }); avisar('senha', null, '') }} />
                  <button type="button" onClick={() => setVisiveis({ ...visiveis, [campo]: !visiveis[campo] })}
                    aria-label={(visiveis[campo] ? 'Ocultar ' : 'Mostrar ') + titulo.toLowerCase()}>
                    <Icone nome={visiveis[campo] ? 'oculto' : 'olho'} />
                  </button>
                </div>
              </div>)}
            </div>
            <ul className="config-requisitos" aria-label="Requisitos da nova senha">
              {requisitos.map(([titulo, valido]) => <li key={titulo} className={valido ? 'atendido' : undefined}>
                <span aria-label={valido ? 'Atendido' : 'Pendente'}>{valido ? '✓' : '○'}</span> {titulo}
              </li>)}
            </ul>
            {!senhaNoLimite && <p className="config-ajuda">A nova senha é longa demais.</p>}
            {senhas.confirmarSenha && senhas.novaSenha !== senhas.confirmarSenha &&
              <p className="config-ajuda">A confirmação deve ser igual à nova senha.</p>}
            {senhas.senhaAtual && senhas.senhaAtual === senhas.novaSenha &&
              <p className="config-ajuda">A nova senha deve ser diferente da senha atual.</p>}
            <Rodape aviso={avisos.senha} salvando={ocupado === 'senha'} bloqueado={bloqueado || !senhaValida} titulo="Alterar senha" />
          </fieldset>
        </form>
      </Secao>
    </div>
  </div>
}
