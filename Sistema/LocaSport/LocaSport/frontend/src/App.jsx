import { useState } from 'react'
import './App.css'

function App() {

  const [nome, setNome] = useState('')
  const [email, setEmail] = useState('')
  const [cpf, setcpf] = useState('')
  const [telefone, settelefone] = useState('')
  const [senha, setSenha] = useState('')
  const [confirmarSenha, setConfirmarSenha] = useState('')

  console.log({
    nome,
    email,
    cpf,
    telefone,
    senha,
    confirmarSenha
  })

  async function cadastrarAdministrador(evento) {
    evento.preventDefault()
    const dadosCadastro = {
      nome,
      email,
      cpf,
      senha,
      confirmarSenha
    }
    console.log(dadosCadastro)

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
            <span>Organize quadras, horários, reservas e clientes em uma única plataforma.</span>
          </div>
        </div>
      </section>

      <section className="painel-direito">
        <div className="card-formulario">
          <div className="cabecalho-form">
            <h2>Cadastro de Administrador</h2>
            <p>Crie sua conta para gerenciar sua arena esportiva.</p>
          </div>

          <form onSubmit={cadastrarAdministrador}>
            <div className="campo">
              <label>Nome completo</label>
              <input
                type="text"
                placeholder="Digite seu nome completo"
                value={nome}
                onChange={(evento) => setNome(evento.target.value)}
              />
            </div>

            <div className="campo">
              <label>E-mail</label>
              <input
                type="email"
                placeholder="Digite seu e-mail"
                value={email}
                onChange={(evento) => setEmail(evento.target.value)}
              />
            </div>

            <div className="linha-dupla">
              <div className="campo">
                <label>CPF</label>
                <input
                  type="text"
                  placeholder="000.000.000-00"
                  value={cpf}
                  onChange={(evento) => setcpf(evento.target.value)}
                />
              </div>

              <div className="campo">
                <label>Telefone</label>
                <input
                  type="tel"
                  placeholder="(34) 99999-9999"
                  value={telefone}
                  onChange={(evento) => settelefone(evento.target.value)}
                />
              </div>
            </div>

            <div className="linha-dupla">
              <div className="campo">
                <label>Senha</label>
                <input
                  type="password"
                  placeholder="Digite sua senha"
                  value={senha}
                  onChange={(evento) => setSenha(evento.target.value)}
                />
              </div>

              <div className="campo">
                <label>Confirmar senha</label>
                <input
                  type="password"
                  placeholder="Digite sua senha novamente"
                  value={confirmarSenha}
                  onChange={(evento) => setConfirmarSenha(evento.target.value)}
                />
              </div>
            </div>

            <button type="submit">
              Criar minha conta
            </button>
          </form>
        </div>
      </section>
    </main>
  )
}

export default App