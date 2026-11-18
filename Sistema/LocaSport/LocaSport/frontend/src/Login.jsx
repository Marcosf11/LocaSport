
import { useState } from 'react'

function Login({ onLoginSucesso }) {
    const [cpf, setCpf] = useState('')
    const [senha, setSenha] = useState('')
    const [mensagem, setMensagem] = useState('')
    const [carregando, setCarregando] = useState(false)

    async function fazerLogin(evento) {
        evento.preventDefault()

        setMensagem('')
        setCarregando(true)

        try {
            const resposta = await fetch(
                'https://locasport-api-b8c2gagrd8hqhmc9.southafricanorth-01.azurewebsites.net/auth/login',
                {
                    method: 'POST',
                    headers: {
                        'Content-Type': 'application/json'
                    },
                    body: JSON.stringify({ cpf, senha })
                }
            )

            const dados = await resposta.json()

            if (!resposta.ok) {
                throw new Error(
                    dados.mensagem || dados.message || 'CPF ou senha incorretos.'
                )
            }

            const token = dados.token || dados.accessToken || dados.jwt

            if (token) {
                localStorage.setItem('token', token)
            }

            setMensagem('Login realizado com sucesso!')
            console.log('Resposta do login:', dados)
            onLoginSucesso?.()

        } catch (erro) {
            setMensagem(erro.message)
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
                    <p className="subtitulo-marca">
                        GESTÃO DE ARENAS ESPORTIVAS
                    </p>

                    <div className="texto-destaque">
                        <h2>Gerencie sua arena com mais facilidade.</h2>
                        <span>
                            Organize quadras, horários, reservas e clientes
                            em uma única plataforma.
                        </span>
                    </div>
                </div>
            </section>

            <section className="painel-direito">
                <div className="card-formulario">
                    <div className="cabecalho-form">
                        <h2>Bem-vindo de volta!</h2>
                        <p>Acesse sua conta no LocaSport.</p>
                    </div>

                    <form onSubmit={fazerLogin}>
                        <div className="campo">
                            <label>CPF</label>
                            <input
                                type="text"
                                placeholder="Digite seu CPF"
                                value={cpf}
                                onChange={(evento) => setCpf(evento.target.value)}
                                required
                            />
                        </div>

                        <div className="campo">
                            <label>Senha</label>
                            <input
                                type="password"
                                placeholder="Digite sua senha"
                                value={senha}
                                onChange={(evento) => setSenha(evento.target.value)}
                                required
                            />
                        </div>

                        {mensagem && (
                            <p className="mensagem-login">{mensagem}</p>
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
