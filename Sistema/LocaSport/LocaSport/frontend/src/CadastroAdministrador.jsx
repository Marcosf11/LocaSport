import { useState } from 'react'
import { cadastrarAdministrador, validarNovaSenha } from './auth'
import './Configuracoes.css'

const inicial = { nome: '', email: '', cpf: '', telefone: '', senha: '', confirmarSenha: '' }
const campos = [
  ['nome', 'Nome completo', 'text', 'off'],
  ['email', 'E-mail', 'email', 'off'],
  ['cpf', 'CPF', 'text', 'off', 'numeric'],
  ['telefone', 'Telefone', 'tel', 'off'],
  ['senha', 'Senha', 'password', 'new-password'],
  ['confirmarSenha', 'Confirmar senha', 'password', 'new-password']
]

export default function CadastroAdministrador({ onVoltar }) {
  const [dados, setDados] = useState(inicial)
  const [aviso, setAviso] = useState(null)
  const [carregando, setCarregando] = useState(false)

  async function enviar(evento) {
    evento.preventDefault()
    if (carregando) return
    const problema = validarNovaSenha(dados.senha)
      || (dados.senha !== dados.confirmarSenha ? 'A confirmação não coincide com a senha.' : '')
    if (problema) {
      setAviso({ tipo: 'erro', texto: problema })
      return
    }

    setCarregando(true)
    setAviso(null)
    try {
      await cadastrarAdministrador({
        ...dados,
        nome: dados.nome.trim(),
        email: dados.email.trim(),
        cpf: dados.cpf.replace(/\D/g, ''),
        telefone: dados.telefone.trim()
      })
      setDados(inicial)
      setAviso({ tipo: 'sucesso', texto: 'Administrador cadastrado. Ele já pode entrar com o CPF e a senha informados.' })
    } catch (erro) {
      setAviso({ tipo: 'erro', texto: erro.message })
    } finally {
      setCarregando(false)
    }
  }

  return (
    <section className="configuracoes">
      <header className="config-topo">
        <button className="config-botao" type="button" onClick={onVoltar}>Voltar aos administradores</button>
        <h1>Cadastrar administrador</h1>
      </header>
      <form className="config-card" onSubmit={enviar}>
        {campos.map(([campo, rotulo, tipo, autoComplete, inputMode]) => (
          <div key={campo} className="config-campo">
            <label htmlFor={`novo-admin-${campo}`}>{rotulo}</label>
            <input id={`novo-admin-${campo}`} type={tipo} autoComplete={autoComplete} inputMode={inputMode}
              value={dados[campo]} required disabled={carregando}
              onChange={evento => setDados(anterior => ({ ...anterior, [campo]: evento.target.value }))} />
          </div>
        ))}
        {aviso && <p className={`config-aviso ${aviso.tipo}`} role={aviso.tipo === 'erro' ? 'alert' : 'status'}>{aviso.texto}</p>}
        <button className="config-botao" type="submit" disabled={carregando}>
          {carregando ? 'Cadastrando…' : 'Cadastrar administrador'}
        </button>
      </form>
    </section>
  )
}
