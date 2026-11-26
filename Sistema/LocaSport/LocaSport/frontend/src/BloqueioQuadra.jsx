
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
            <header className="cabecalho-disponibilidade">
                <div>
                    <h2>Bloqueios da quadra</h2>
                    <p>{[quadra.arena?.nome, quadra.descricao].filter(Boolean).join(' · ')}</p>
                </div>
                <button className="disponibilidade-secundario" type="button" onClick={voltar}>‹ Voltar para quadras</button>
            </header>

            <div className="paineis-disponibilidade">
                <form className="formulario-disponibilidade" onSubmit={salvarBloqueio}>
                    <h3>Novo bloqueio</h3>
                    <label className="campo-disponibilidade">
                        Data
                        <input type="date" value={data} onChange={e => setData(e.target.value)}
                            min={new Date().toLocaleDateString('en-CA')} required />
                    </label>
                    <div className="horarios-disponibilidade">
                        <label className="campo-disponibilidade">
                            Horário inicial
                            <input type="time" value={horaInicio} onChange={e => setHoraInicio(e.target.value)} required />
                        </label>
                        <label className="campo-disponibilidade">
                            Horário final
                            <input type="time" value={horaFim} onChange={e => setHoraFim(e.target.value)} required />
                        </label>
                    </div>
                    <label className="campo-disponibilidade">
                        Motivo do bloqueio
                        <input type="text" value={motivo} onChange={e => setMotivo(e.target.value)}
                            placeholder="Ex.: Manutenção da quadra" maxLength={255} required />
                    </label>
                    {erro && <p className="erro-disponibilidade" role="alert">{erro}</p>}
                    <button className="disponibilidade-primario" type="submit" disabled={salvando}>
                        {salvando ? 'Salvando…' : 'Cadastrar bloqueio'}
                    </button>
                </form>

                <section className="lista-disponibilidade">
                    <h3>Bloqueios cadastrados</h3>
                    {carregando ? <p role="status">Carregando bloqueios…</p> : bloqueios.length === 0 ? (
                        <p>Nenhum bloqueio cadastrado para esta quadra.</p>
                    ) : (
                        <ul className="tabela-disponibilidade">
                            {bloqueios.map(bloqueio => (
                                <li className="item-disponibilidade" key={bloqueio.id}>
                                    <div>
                                        <strong>{new Date(`${bloqueio.data}T12:00:00`).toLocaleDateString('pt-BR')}</strong>
                                        <span>{bloqueio.horaInicio} às {bloqueio.horaFim}</span>
                                        <span>{bloqueio.motivo}</span>
                                    </div>
                                    <button className="disponibilidade-excluir" type="button"
                                        onClick={() => excluirBloqueio(bloqueio.id)}>Excluir</button>
                                </li>
                            ))}
                        </ul>
                    )}
                </section>
            </div>
        </div>
    )
}

export default BloqueioQuadra
