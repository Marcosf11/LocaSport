
import { useState } from 'react'
import './App.css'
import Login from './Login'
import Dashboard from './Dashboard'
import { sessaoValida, obterUsuario, encerrarSessao, ehAdministrador } from './auth'

function App() {
  const [usuario, setUsuario] = useState(() =>
    sessaoValida() ? obterUsuario() : null
  )

  const [avisoLogin, setAvisoLogin] = useState('')

  function sair(motivo) {
    encerrarSessao()
    setAvisoLogin(motivo === 'senhaAlterada' ? 'Senha alterada. Entre novamente com a nova senha.' : '')
    setUsuario(null)
  }

  if (!usuario || !ehAdministrador(usuario)) {
    return <Login aviso={avisoLogin} onLoginSucesso={conta => {
      setAvisoLogin('')
      setUsuario(conta)
    }} />
  }

  return (
    <Dashboard
      usuario={usuario}
      onSair={sair}
      onUsuarioAtualizado={setUsuario}
    />
  )
}
export default App
