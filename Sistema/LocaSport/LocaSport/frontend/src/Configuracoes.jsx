import { useEffect, useState } from 'react'
import './Configuracoes.css'
import {
  buscarMinhaConta,
  atualizarMinhaConta,
  alterarMinhaSenha,
  atualizarUsuarioSalvo,
  validarNovaSenha,
  emailValido
} from './auth'

function Aviso({ aviso }) {
  if (!aviso) return null
  return (
    <p className={`config-aviso ${aviso.tipo}`} role={aviso.tipo === 'erro' ? 'alert' : 'status'}>
      {aviso.texto}
    </p>
  )
}

function Configuracoes({ usuario, onUsuarioAtualizado, onSenhaAlterada, onCadastrarAdministrador }) {
  const [nome, setNome] = useState(usuario?.nome || '')
  const [email, setEmail] = useState('')
  const [original, setOriginal] = useState({ nome: usuario?.nome || '', email: '' })
  const [carregando, setCarregando] = useState(true)
  const [salvandoDados, setSalvandoDados] = useState(false)
  const [avisoDados, setAvisoDados] = useState(null)

  const [senhaAtual, setSenhaAtual] = useState('')
  const [novaSenha, setNovaSenha] = useState('')
  const [confirmarSenha, setConfirmarSenha] = useState('')
  const [mostrarSenha, setMostrarSenha] = useState(false)
  const [salvandoSenha, setSalvandoSenha] = useState(false)
  const [avisoSenha, setAvisoSenha] = useState(null)

  useEffect(() => {
    let ativo = true

    buscarMinhaConta(usuario.id)
      .then((conta) => {
        if (!ativo || !conta) return
        setNome(conta.nome || '')
        setEmail(conta.email || '')
        setOriginal({ nome: conta.nome || '', email: conta.email || '' })
      })
      .catch((falha) => ativo && setAvisoDados({ tipo: 'erro', texto: falha.message }))
      .finally(() => ativo && setCarregando(false))

    return () => { ativo = false }
  }, [usuario.id])

  const dadosAlterados = nome.trim() !== original.nome || email.trim() !== original.email

  async function salvarDados(evento) {
    evento.preventDefault()
    setAvisoDados(null)

    const nomeLimpo = nome.trim()
    const emailLimpo = email.trim()

    if (nomeLimpo.length < 3) {
      setAvisoDados({ tipo: 'erro', texto: 'Informe seu nome completo.' })
      return
    }
    if (!emailValido(emailLimpo)) {
      setAvisoDados({ tipo: 'erro', texto: 'Informe um e-mail válido.' })
      return
    }

    const alteracoes = {}
    if (nomeLimpo !== original.nome) alteracoes.nome = nomeLimpo
    if (emailLimpo !== original.email) alteracoes.email = emailLimpo

    setSalvandoDados(true)
    try {
      const conta = await atualizarMinhaConta(usuario.id, alteracoes)
      const novoNome = conta?.nome || nomeLimpo
      setOriginal({ nome: novoNome, email: conta?.email || emailLimpo })
      onUsuarioAtualizado?.(atualizarUsuarioSalvo({ nome: novoNome }))
      setAvisoDados({ tipo: 'sucesso', texto: 'Dados atualizados com sucesso!' })
    } catch (falha) {
      setAvisoDados({ tipo: 'erro', texto: falha.message })
    } finally {
      setSalvandoDados(false)
    }
  }

  async function salvarSenha(evento) {
    evento.preventDefault()
    setAvisoSenha(null)

    const problema = validarNovaSenha(novaSenha)
    if (problema) {
      setAvisoSenha({ tipo: 'erro', texto: problema })
      return
    }
    if (novaSenha !== confirmarSenha) {
      setAvisoSenha({ tipo: 'erro', texto: 'A confirmação não é igual à nova senha.' })
      return
    }

    setSalvandoSenha(true)
    try {
      await alterarMinhaSenha({ senhaAtual, novaSenha, confirmarSenha })
      onSenhaAlterada()
    } catch (falha) {
      setAvisoSenha({ tipo: 'erro', texto: falha.message })
    } finally {
      setSalvandoSenha(false)
    }
  }

  return (
    <div className="configuracoes">
      <header className="config-topo">
        <h1>Configurações</h1>
        <p>Gerencie os dados da sua conta.</p>
      </header>

      <section className="config-card">
        <h2>Administradores</h2>
        <button type="button" className="config-botao" onClick={onCadastrarAdministrador}>Cadastrar administrador</button>
      </section>

      <section className="config-card">
        <h2>Dados pessoais</h2>
        <p className="config-descricao">Seu nome aparece no menu e nos registros do sistema.</p>

        <form onSubmit={salvarDados} noValidate>
          <div className="config-campo">
            <label htmlFor="config-nome">Nome completo</label>
            <input
              id="config-nome"
              type="text"
              value={nome}
              onChange={(e) => setNome(e.target.value)}
              disabled={carregando}
              autoComplete="name"
            />
          </div>

          <div className="config-campo">
            <label htmlFor="config-email">E-mail</label>
            <input
              id="config-email"
              type="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              disabled={carregando}
              placeholder={carregando ? 'Carregando...' : ''}
              autoComplete="email"
            />
          </div>

          <div className="config-campo">
            <label>Perfil</label>
            <input type="text" value={usuario?.perfil || ''} disabled />
          </div>

          <Aviso aviso={avisoDados} />

          <button
            type="submit"
            className="config-botao"
            disabled={carregando || salvandoDados || !dadosAlterados}
          >
            {salvandoDados ? 'Salvando...' : 'Salvar alterações'}
          </button>
        </form>
      </section>

      <section className="config-card">
        <h2>Alterar senha</h2>
        <p className="config-descricao">
          Mínimo de 8 caracteres, com letra maiúscula, minúscula, número e caractere especial.
        </p>

        <form onSubmit={salvarSenha}>
          <div className="config-campo">
            <label htmlFor="config-senha-atual">Senha atual</label>
            <input id="config-senha-atual" type={mostrarSenha ? 'text' : 'password'}
              value={senhaAtual} onChange={e => setSenhaAtual(e.target.value)} autoComplete="current-password" required />
          </div>
          <div className="config-campo">
            <label htmlFor="config-nova-senha">Nova senha</label>
            <input
              id="config-nova-senha"
              type={mostrarSenha ? 'text' : 'password'}
              value={novaSenha}
              onChange={(e) => setNovaSenha(e.target.value)}
              autoComplete="new-password"
              required
            />
          </div>

          <div className="config-campo">
            <label htmlFor="config-confirmar-senha">Confirmar nova senha</label>
            <input
              id="config-confirmar-senha"
              type={mostrarSenha ? 'text' : 'password'}
              value={confirmarSenha}
              onChange={(e) => setConfirmarSenha(e.target.value)}
              autoComplete="new-password"
              required
            />
          </div>

          <label className="config-checkbox">
            <input
              type="checkbox"
              checked={mostrarSenha}
              onChange={(e) => setMostrarSenha(e.target.checked)}
            />
            Mostrar senhas
          </label>

          <Aviso aviso={avisoSenha} />

          <button
            type="submit"
            className="config-botao"
            disabled={salvandoSenha || !senhaAtual || !novaSenha || !confirmarSenha}
          >
            {salvandoSenha ? 'Alterando...' : 'Alterar senha'}
          </button>
        </form>
      </section>
    </div>
  )
}

export default Configuracoes
