
import { useEffect, useState } from 'react'
import './App.css'
import Login from './Login'
import Dashboard from './Dashboard'
import { Aviso, Botao, Dialogo } from './GestaoUI'
import { recuperarSessao, limparAutenticacaoAntiga, encerrarSessao, ehAdministrador } from './auth'

function App() {
  const [usuario, setUsuario] = useState(undefined)
  const [confirmarSaida, setConfirmarSaida] = useState(false)
  const [saindo, setSaindo] = useState(false)
  const [erroSaida, setErroSaida] = useState('')
  const [avisoLogin, setAvisoLogin] = useState('')

  useEffect(() => {
    limparAutenticacaoAntiga()
    const controle = new AbortController()
    recuperarSessao(controle.signal)
      .then(conta => { if (!controle.signal.aborted) setUsuario(conta) })
      .catch(erro => {
        if (controle.signal.aborted) return
        setAvisoLogin(erro.message)
        setUsuario(null)
      })
    return () => controle.abort()
  }, [])

  async function sair(motivo) {
    if (saindo) return
    setSaindo(true)
    setErroSaida('')
    try {
      const revogadas = await encerrarSessao()
      if (motivo === 'senhaAlterada') {
        setAvisoLogin('Senha alterada. Entre novamente com a nova senha.')
      } else {
        setAvisoLogin(revogadas ? 'Todas as sessões foram encerradas.' : 'Sua sessão expirou.')
      }
      setConfirmarSaida(false)
      setUsuario(null)
    } catch {
      setErroSaida('Não foi possível confirmar o encerramento das sessões. Tente novamente.')
    } finally {
      setSaindo(false)
    }
  }

  function solicitarSaida(motivo) {
    if (motivo === 'senhaAlterada') return sair(motivo)
    setErroSaida('')
    setConfirmarSaida(true)
  }

  function cancelarSaida() {
    if (saindo) return
    setConfirmarSaida(false)
    setErroSaida('')
  }

  if (usuario === undefined) {
    return <main className="sessao-carregando" role="status" aria-label="Carregando sessão">
      <span className="sessao-carregando-indicador" aria-hidden="true" />
    </main>
  }

  if (!usuario || !ehAdministrador(usuario)) {
    return <Login aviso={avisoLogin} onLoginSucesso={conta => {
      setAvisoLogin('')
      setUsuario(conta)
    }} />
  }

  return (
    <>
      {!confirmarSaida && <Aviso erro>{erroSaida}</Aviso>}
      <Dashboard
        usuario={usuario}
        onSair={solicitarSaida}
        onUsuarioAtualizado={setUsuario}
      />
      {confirmarSaida && <Dialogo titulo="Sair da conta?" cancelar={cancelarSaida}>
        <p>Você sairá desta conta em todos os dispositivos, inclusive no aplicativo.</p>
        <Aviso erro>{erroSaida}</Aviso>
        <div className="gestao-acoes" aria-busy={saindo}>
          <Botao variante="secundario" autoFocus disabled={saindo} onClick={cancelarSaida}>Continuar conectado</Botao>
          <Botao variante="perigo" disabled={saindo} onClick={() => sair()}>
            {saindo ? 'Saindo…' : 'Sair da conta'}
          </Botao>
        </div>
      </Dialogo>}
    </>
  )
}
export default App
