
import { useEffect, useState } from 'react'
import './Disponibilidade.css'

const url = 'https://locasport-api-b8c2gagrd8hqhmc9.southafricanorth-01.azurewebsites.net'

function BloqueioQuadra({ quadra, voltar }) {

    const [bloqueios, setBloqueios] = useState([])
    const [data, setData] = useState('')
    const [horaInicio, setHoraInicio] = useState('08:00')
    const [horaFim, setHoraFim] = useState('22:00')
    const [motivo, setMotivo] = useState('')

    const [carregando, setCarregando] = useState(false)
    const [salvando, setSalvando] = useState(false)
    const [erro, setErro] = useState('')

    async function carregarBloqueios() {
        try {
            setCarregando(true)
            setErro('')

            const token = localStorage.getItem('token')

            const resposta = await fetch(
                `${url}/bloqueios/quadra/${quadra.id}`,
                {
                    headers: {
                        Authorization: `Bearer ${token}`
                    }
                }
            )

            if (!resposta.ok) {
                throw new Error('Não foi possível carregar os bloqueios.')
            }

            const dados = await resposta.json()
            setBloqueios(dados)

        } catch (error) {
            setErro(error.message)
        } finally {
            setCarregando(false)
        }
    }

    useEffect(() => {
        if (quadra?.id) {
            carregarBloqueios()
        }
    }, [quadra?.id])

    async function salvarBloqueio(event) {
        event.preventDefault()

        try {
            setSalvando(true)
            setErro('')

            const token = localStorage.getItem('token')

            const resposta = await fetch(`${url}/bloqueios`, {
                method: 'POST',
                headers: {
                    'Content-Type': 'application/json',
                    Authorization: `Bearer ${token}`
                },
                body: JSON.stringify({
                    data,
                    horaInicio,
                    horaFim,
                    motivo,
                    quadra: {
                        id: quadra.id
                    }
                })
            })

            if (!resposta.ok) {
                const mensagem = await resposta.text()
                throw new Error(
                    mensagem || 'Não foi possível cadastrar o bloqueio.'
                )
            }

            setData('')
            setHoraInicio('08:00')
            setHoraFim('22:00')
            setMotivo('')

            await carregarBloqueios()

            alert('Bloqueio cadastrado com sucesso!')

        } catch (error) {
            setErro(error.message)
        } finally {
            setSalvando(false)
        }
    }

    async function excluirBloqueio(id) {
        if (!window.confirm('Deseja realmente excluir este bloqueio?')) {
            return
        }

        try {
            setErro('')

            const token = localStorage.getItem('token')

            const resposta = await fetch(`${url}/bloqueios/${id}`, {
                method: 'DELETE',
                headers: {
                    Authorization: `Bearer ${token}`
                }
            })

            if (!resposta.ok) {
                const mensagem = await resposta.text()
                throw new Error(
                    mensagem || 'Não foi possível excluir o bloqueio.'
                )
            }

            await carregarBloqueios()

            alert('Bloqueio excluído com sucesso!')

        } catch (error) {
            setErro(error.message)
        }
    }

    return (
        <div className="pagina-disponibilidade">

            <div className="cabecalho-disponibilidade">
                <div>
                    <h1>Bloqueios da quadra</h1>
                    <p>{quadra.descricao}</p>
                </div>

                <button type="button" onClick={voltar}>
                    Voltar para quadras
                </button>
            </div>

            <form
                className="formulario-disponibilidade"
                onSubmit={salvarBloqueio}
            >
                <h2>Novo bloqueio</h2>

                <label>Data</label>

                <input
                    type="date"
                    value={data}
                    onChange={e => setData(e.target.value)}
                    min={new Date().toLocaleDateString('en-CA')}
                    required
                />

                <label>Horário inicial</label>

                <input
                    type="time"
                    value={horaInicio}
                    onChange={e => setHoraInicio(e.target.value)}
                    required
                />

                <label>Horário final</label>

                <input
                    type="time"
                    value={horaFim}
                    onChange={e => setHoraFim(e.target.value)}
                    required
                />

                <label>Motivo do bloqueio</label>

                <input
                    type="text"
                    value={motivo}
                    onChange={e => setMotivo(e.target.value)}
                    placeholder="Ex.: Manutenção ou evento particular"
                    maxLength={255}
                    required
                />

                {erro && <p className="erro-disponibilidade">{erro}</p>}

                <button type="submit" disabled={salvando}>
                    {salvando ? 'Salvando...' : 'Cadastrar bloqueio'}
                </button>
            </form>

            <div className="horarios-disponibilidade">
                <h2>Bloqueios cadastrados</h2>

                {carregando ? (
                    <p>Carregando bloqueios...</p>
                ) : bloqueios.length === 0 ? (
                    <p>Nenhum bloqueio cadastrado para esta quadra.</p>
                ) : (
                    <div className="lista-disponibilidade">
                        {bloqueios.map(bloqueio => (
                            <div
                                className="item-disponibilidade"
                                key={bloqueio.id}
                            >
                                <div>
                                    <strong>
                                        {new Date(`${bloqueio.data}T12:00:00`).toLocaleDateString('pt-BR')}
                                    </strong>

                                    <p>
                                        {bloqueio.horaInicio} às {bloqueio.horaFim}
                                    </p>

                                    <p>
                                        Motivo: {bloqueio.motivo}
                                    </p>
                                </div>

                                <button
                                    type="button"
                                    onClick={() => excluirBloqueio(bloqueio.id)}
                                >
                                    Excluir
                                </button>
                            </div>
                        ))}
                    </div>
                )}
            </div>

        </div>
    )
}

export default BloqueioQuadra
