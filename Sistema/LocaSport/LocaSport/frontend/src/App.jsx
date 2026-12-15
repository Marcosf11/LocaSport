
import { useEffect, useState } from 'react'
import './App.css'
import Login from './Login'
import Dashboard from './Dashboard'
import { recuperarSessao, limparAutenticacaoAntiga, encerrarSessao, ehAdministrador } from './auth'

function App() {
  const [usuario, setUsuario] = useState(null)
  const [carregando, setCarregando] = useState(true)
  const [erroSaida, setErroSaida] = useState('')
  const [avisoLogin, setAvisoLogin] = useState('')

  useEffect(() => {
    limparAutenticacaoAntiga()
    const controle = new AbortController()
    recuperarSessao(controle.signal)
      .then(conta => { if (!controle.signal.aborted) setUsuario(conta) })
      .catch(erro => { if (!controle.signal.aborted) setAvisoLogin(erro.message) })
      .finally(() => { if (!controle.signal.aborted) setCarregando(false) })
    return () => controle.abort()
  }, [])

  async function sair(motivo) {
    if (motivo !== 'senhaAlterada' && !window.confirm('Sair encerra todas as sessões desta conta, incluindo o aplicativo. Continuar?')) return
    setErroSaida('')
    try {
      const revogadas = await encerrarSessao()
      if (motivo === 'senhaAlterada') {
        setAvisoLogin('Senha alterada. Entre novamente com a nova senha.')
      } else {
        setAvisoLogin(revogadas ? 'Todas as sessões foram encerradas.' : 'Sua sessão expirou.')
      }
      setUsuario(null)
    } catch (erro) {
      setErroSaida(erro.message)
    }
  }

  if (carregando) return <p role="status">Verificando sessão…</p>

  if (!usuario || !ehAdministrador(usuario)) {
    return <Login aviso={avisoLogin} onLoginSucesso={conta => {
      setAvisoLogin('')
      setUsuario(conta)
    }} />
  }

  return (
    <>
    {erroSaida && <p role="alert">{erroSaida}</p>}
    <Dashboard
      usuario={usuario}
      onSair={sair}
      onUsuarioAtualizado={setUsuario}
    />
    </>
  )
}
export default App
