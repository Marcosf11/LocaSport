
import './App.css'

function App() {
  return (
    <main className="pagina">
      <section className="painel-esquerdo">
        <h1>LOCASPORT</h1>
        <p>GESTÃO DE ARENAS ESPORTIVAS</p>
      </section>

      <section className="painel-direito">
        <h2>Cadastro de Administrador</h2>
        <p>Crie sua conta para gerenciar sua arena esportiva.</p>

        <form>
          <div>
            <label>Nome completo</label>
            <input
              type="text"
              placeholder="Digite seu nome completo"
            />
          </div>

          <div>
            <label>E-mail</label>
            <input
              type="email"
              placeholder="Digite seu e-mail"
            />
          </div>

          <div>
            <label>CPF</label>
            <input
              type="text"
              placeholder="000.000.000-00"
            />
          </div>

          <div>
            <label>Telefone</label>
            <input
              type="tel"
              placeholder="(34) 99999-9999"
            />
          </div>

          <div>
            <label>Senha</label>
            <input
              type="password"
              placeholder="Digite sua senha"
            />
          </div>

          <div>
            <label>Confirmar senha</label>
            <input
              type="password"
              placeholder="Digite sua senha novamente"
            />
          </div>

          <button type="submit">
            Criar minha conta
          </button>
        </form>
      </section>
    </main>
  )
}

export default App
