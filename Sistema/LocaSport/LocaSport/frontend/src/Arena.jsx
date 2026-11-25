
import { useState, useEffect } from 'react'
import './Arena.css'
import Quadra from './Quadra'

function Arena({ acaoInicial }) {
    const [tela, setTela] = useState('lista')
    const [arenaSelecionada, setArenaSelecionada] = useState(null)

    const [arenas, setArenas] = useState([])
    const [quadras, setQuadras] = useState([])
    const [statusDisponiveis, setStatusDisponiveis] = useState([])

    const [nome, setNome] = useState('')
    const [cnpj, setCnpj] = useState('')
    const [endereco, setEndereco] = useState('')
    const [telefone, setTelefone] = useState('')
    const [descricao, setDescricao] = useState('')
    const [percentualTaxaReserva, setPercentualTaxaReserva] = useState('0')
    const [statusId, setStatusId] = useState('')

    const [erro, setErro] = useState('')
    const [erroQuadras, setErroQuadras] = useState('')
    const [carregando, setCarregando] = useState(true)
    const [carregandoQuadras, setCarregandoQuadras] = useState(false)

    const url = 'https://locasport-api-b8c2gagrd8hqhmc9.southafricanorth-01.azurewebsites.net'

    // CARREGAR ARENAS

    async function carregarArenas(abrirQuadras = false) {
        try {
            setCarregando(true)
            const token = localStorage.getItem('token')

            const resposta = await fetch(`${url}/arenas`, {
                headers: {
                    Authorization: `Bearer ${token}`
                }
            })

            if (!resposta.ok) {
                throw new Error('Não foi possível carregar suas arenas.')
            }

            const dados = await resposta.json()
            setArenas(dados)

            if (abrirQuadras && dados.length > 0) {
                setArenaSelecionada(dados[0])
                setTela('quadras')
                await carregarQuadras(dados[0].id)
            } else if (abrirQuadras && dados.length === 0) {
                setTela('lista')
            }

        } catch (erro) {
            setErro(erro.message)
        } finally {
            setCarregando(false)
        }
    }

    // CARREGAR STATUS

    async function carregarStatus() {
        try {
            const token = localStorage.getItem('token')

            const resposta = await fetch(`${url}/arena-status`, {
                headers: {
                    Authorization: `Bearer ${token}`
                }
            })

            if (!resposta.ok) {
                throw new Error('Não foi possível carregar os status.')
            }

            const dados = await resposta.json()
            setStatusDisponiveis(dados)

        } catch (erro) {
            setErro(erro.message)
        }
    }

    // CARREGAR QUADRAS

    async function carregarQuadras(arenaId) {
        setCarregandoQuadras(true)
        setErroQuadras('')
        setQuadras([])

        try {
            const token = localStorage.getItem('token')

            const resposta = await fetch(
                `${url}/quadras/arena/${arenaId}`,
                {
                    headers: {
                        Authorization: `Bearer ${token}`
                    }
                }
            )

            if (!resposta.ok) {
                throw new Error('Não foi possível carregar as quadras desta arena.')
            }

            const dados = await resposta.json()
            setQuadras(dados)

        } catch (erro) {
            setErroQuadras(erro.message)
        } finally {
            setCarregandoQuadras(false)
        }
    }

    // CARREGAMENTO INICIAL

    useEffect(() => {
        setTela('lista')
        setArenaSelecionada(null)

        carregarArenas(acaoInicial === 'quadras')
        carregarStatus()
    }, [acaoInicial])

    // CADASTRAR ARENA

    async function cadastrarArena(e) {
        e.preventDefault()
        setErro('')

        try {
            const token = localStorage.getItem('token')

            const arena = {
                nome,
                cnpj,
                endereco,
                telefone,
                descricao,
                percentualTaxaReserva: Number(percentualTaxaReserva),
                status: {
                    id: Number(statusId)
                }
            }

            const resposta = await fetch(`${url}/arenas`, {
                method: 'POST',
                headers: {
                    'Content-Type': 'application/json',
                    Authorization: `Bearer ${token}`
                },
                body: JSON.stringify(arena)
            })

            if (!resposta.ok) {
                throw new Error('Não foi possível cadastrar a arena.')
            }

            await resposta.json()

            setNome('')
            setCnpj('')
            setEndereco('')
            setTelefone('')
            setDescricao('')
            setPercentualTaxaReserva('0')
            setStatusId('')

            await carregarArenas()

            setTela('lista')
            alert('Arena cadastrada com sucesso!')

        } catch (erro) {
            setErro(erro.message)
        }
    }

    // VISUALIZAR ARENA

    function visualizarArena(arena) {
        setArenaSelecionada(arena)
        setTela('quadras')
        carregarQuadras(arena.id)
    }

    return (
        <div className="pagina-arena">

            {/* TELA 1: LISTA DE ARENAS */}

            {tela === 'lista' && (
                <>
                    <div className="cabecalho-arena">
                        <div>
                            <h1>Minhas Arenas</h1>
                            <p>Gerencie suas arenas esportivas.</p>
                        </div>

                        <button onClick={() => {
                            setErro('')
                            setTela('cadastro')
                        }}>
                            + Cadastrar nova arena
                        </button>
                    </div>

                    {erro && <p>{erro}</p>}

                    {carregando ? (
                        <p>Carregando arenas...</p>
                    ) : arenas.length === 0 ? (
                        <div className="arena-vazia">
                            <h3>Nenhuma arena cadastrada</h3>
                            <p>Comece cadastrando sua primeira arena.</p>

                            <button onClick={() => setTela('cadastro')}>
                                Cadastrar arena
                            </button>
                        </div>
                    ) : (
                        <div className="lista-arenas">
                            {arenas.map((arena) => (
                                <div className="card-arena" key={arena.id}>
                                    <h3>{arena.nome}</h3>

                                    <p>{arena.endereco}</p>
                                    <p>Telefone: {arena.telefone}</p>

                                    <p>
                                        Taxa de reserva: {' '}
                                        {Number(arena.percentualTaxaReserva).toFixed(2)}%
                                    </p>

                                    <span className="status-arena">
                                        {arena.status?.descricao}
                                    </span>

                                    <button onClick={() => visualizarArena(arena)}>
                                        Visualizar
                                    </button>
                                </div>
                            ))}
                        </div>
                    )}
                </>
            )}

            {/* TELA 2: CADASTRO DE ARENA */}

            {tela === 'cadastro' && (
                <>
                    <div className="cabecalho-arena">
                        <div>
                            <h1>Cadastrar Arena</h1>
                            <p>Cadastre uma nova arena esportiva.</p>
                        </div>

                        <button
                            type="button"
                            onClick={() => {
                                setErro('')
                                setTela('lista')
                            }}
                        >
                            Voltar
                        </button>
                    </div>

                    {erro && <p>{erro}</p>}

                    <form onSubmit={cadastrarArena}>
                        <label>Nome da arena</label>
                        <input
                            required
                            value={nome}
                            onChange={(e) => setNome(e.target.value)}
                            placeholder="Ex: Arena Esportiva"
                        />

                        <label>CNPJ</label>
                        <input
                            required
                            value={cnpj}
                            onChange={(e) => setCnpj(e.target.value)}
                            placeholder="Digite o CNPJ"
                        />

                        <label>Endereço</label>
                        <input
                            required
                            value={endereco}
                            onChange={(e) => setEndereco(e.target.value)}
                            placeholder="Endereço completo"
                        />

                        <label>Telefone</label>
                        <input
                            value={telefone}
                            onChange={(e) => setTelefone(e.target.value)}
                            placeholder="Telefone de contato"
                        />

                        <label>Descrição</label>
                        <textarea
                            value={descricao}
                            onChange={(e) => setDescricao(e.target.value)}
                            placeholder="Conte um pouco sobre sua arena"
                        />

                        <label>Taxa de reserva (%)</label>
                        <input
                            type="number"
                            min="0"
                            max="100"
                            step="0.01"
                            value={percentualTaxaReserva}
                            onChange={(e) => setPercentualTaxaReserva(e.target.value)}
                        />

                        <label>Status</label>
                        <select
                            required
                            value={statusId}
                            onChange={(e) => setStatusId(e.target.value)}
                        >
                            <option value="">Selecione o status</option>

                            {statusDisponiveis.map((status) => (
                                <option key={status.id} value={status.id}>
                                    {status.descricao}
                                </option>
                            ))}
                        </select>

                        <button type="submit">
                            Cadastrar Arena
                        </button>
                    </form>
                </>
            )}

            {/* TELA 3: QUADRAS DA ARENA */}

            {tela === 'quadras' && arenaSelecionada && (
                <>
                    {erroQuadras && <p>{erroQuadras}</p>}

                    {carregandoQuadras ? (
                        <p>Carregando quadras...</p>
                    ) : (
                        <Quadra
                            arena={arenaSelecionada}
                            acaoInicial={acaoInicial}
                            voltar={() => {
                                setErroQuadras('')
                                setTela('lista')
                            }}
                        />
                    )}
                </>
            )}

        </div>
    )
}

export default Arena
