import { useState } from 'react'
import './Login.css'
import {
  login,
  salvarSessao,
  formatarCpf,
  cpfValido,
  ehAdministrador
} from './auth'

function Login({ onLoginSucesso, aviso }) {
  const [cpf, setCpf] = useState('')
  const [senha, setSenha] = useState('')
  const [mostrarSenha, setMostrarSenha] = useState(false)
  const [erro, setErro] = useState('')
  const [carregando, setCarregando] = useState(false)

  async function fazerLogin(evento) {
    evento.preventDefault()
    setErro('')

    if (!cpfValido(cpf)) {
      setErro('Informe um CPF válido.')
      return
    }

    if (!senha) {
      setErro('Informe sua senha.')
      return
    }

    setCarregando(true)

    try {
      const sessao = await login(cpf, senha)

      if (!ehAdministrador(sessao.usuario)) {
        setErro('O acesso web é exclusivo para administradores. Clientes devem usar o aplicativo LocaSport.')
        return
      }

      salvarSessao(sessao)
      onLoginSucesso?.(sessao.usuario)
    } catch (falha) {
      setErro(falha.message)
    } finally {
      setCarregando(false)
    }
  }

  return (
    <main className="pagina">
      <section className="painel-esquerdo">
        <div className="conteudo-marca">
          <h1>LOCASPORT</h1>
          <div className="linha-verde"></div>
          <p className="subtitulo-marca">GESTÃO DE ARENAS ESPORTIVAS</p>

          <div className="texto-destaque">
            <h2>Gerencie sua arena com mais facilidade.</h2>
            <span>
              Organize quadras, horários, reservas e clientes em uma única plataforma.
            </span>
          </div>
        </div>
      </section>

      <section className="painel-direito">
        <div className="card-formulario card-login">
          <div className="marca-mobile">
            <h1>LOCASPORT</h1>
            <div className="linha-verde"></div>
          </div>

          <div className="cabecalho-form">
            <h2>Bem-vindo de volta!</h2>
            <p>Acesse o painel administrativo do LocaSport.</p>
          </div>

          {aviso && <p className="aviso-login" role="status">{aviso}</p>}
          <form onSubmit={fazerLogin} noValidate>
            <div className="campo">
              <label htmlFor="cpf">CPF</label>
              <input
                id="cpf"
                type="text"
                inputMode="numeric"
                autoComplete="username"
                placeholder="000.000.000-00"
                value={cpf}
                onChange={(evento) => setCpf(formatarCpf(evento.target.value))}
                aria-invalid={Boolean(erro)}
                autoFocus
              />
            </div>

            <div className="campo">
              <label htmlFor="senha">Senha</label>
              <div className="campo-senha">
                <input
                  id="senha"
                  type={mostrarSenha ? 'text' : 'password'}
                  autoComplete="current-password"
                  placeholder="Digite sua senha"
                  value={senha}
                  onChange={(evento) => setSenha(evento.target.value)}
                  aria-invalid={Boolean(erro)}
                />
                <button
                  type="button"
                  className="botao-mostrar-senha"
                  onClick={() => setMostrarSenha((atual) => !atual)}
                  aria-label={mostrarSenha ? 'Ocultar senha' : 'Mostrar senha'}
                >
                  {mostrarSenha ? 'Ocultar' : 'Mostrar'}
                </button>
              </div>
            </div>

            {erro && (
              <p className="mensagem-erro" role="alert">{erro}</p>
            )}

            <button type="submit" disabled={carregando}>
              {carregando ? 'Entrando...' : 'Entrar'}
            </button>
          </form>
        </div>
      </section>
    </main>
  )
}

export default Login
