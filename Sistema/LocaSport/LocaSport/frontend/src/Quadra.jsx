
import { useEffect, useState } from 'react'
import './Quadra.css'

const url = 'https://locasport-api-b8c2gagrd8hqhmc9.southafricanorth-01.azurewebsites.net'

function Quadra({ arena, voltar }) {

    const [quadras, setQuadras] = useState([])
    const [statusQuadras, setStatusQuadras] = useState([])

    const [carregando, setCarregando] = useState(false)
    const [mostrarCadastro, setMostrarCadastro] = useState(false)
    const [salvando, setSalvando] = useState(false)

    const [descricao, setDescricao] = useState('')
    const [statusId, setStatusId] = useState('')

    const [erro, setErro] = useState('')

    const [foto, setFoto] = useState(null)
    const [previewFoto, setPreviewFoto] = useState('')

    // Carrega as quadras da arena selecionada
    async function carregarQuadras() {
        try {
            setCarregando(true)
            setErro('')

            const token = localStorage.getItem('token')

            const resposta = await fetch(
                `${url}/quadras/arena/${arena.id}`,
                {
                    headers: {
                        Authorization: `Bearer ${token}`
                    }
                }
            )

            if (!resposta.ok) {
                throw new Error('Não foi possível carregar as quadras.')
            }

            const dados = await resposta.json()
            setQuadras(dados)

        } catch (error) {
            setErro(error.message)
        } finally {
            setCarregando(false)
        }
    }

    // Carrega os status disponíveis
    async function carregarStatus() {
        try {
            const token = localStorage.getItem('token')

            const resposta = await fetch(`${url}/quadra-status`, {
                headers: {
                    Authorization: `Bearer ${token}`
                }
            })

            if (!resposta.ok) {
                throw new Error('Não foi possível carregar os status das quadras.')
            }

            const dados = await resposta.json()
            setStatusQuadras(dados)

            const statusAtivo = dados.find(
                status => status.descricao?.toLowerCase() === 'ativa'
            )

            if (statusAtivo) {
                setStatusId(String(statusAtivo.id))
            }

        } catch (error) {
            setErro(error.message)
        }
    }

    // Carrega os dados ao selecionar uma arena
    useEffect(() => {
        if (arena?.id) {
            setQuadras([])
            setStatusQuadras([])
            setStatusId('')
            setDescricao('')
            setMostrarCadastro(false)

            carregarQuadras()
            carregarStatus()
        }
    }, [arena?.id])

    // Seleciona a foto
    function selecionarFoto(event) {
        const arquivo = event.target.files[0]

        if (!arquivo) return

        if (arquivo.size > 5 * 1024 * 1024) {
            alert('A imagem não pode ultrapassar 5 MB.')
            event.target.value = ''
            return
        }

        if (!['image/jpeg', 'image/png', 'image/webp'].includes(arquivo.type)) {
            alert('Utilize uma imagem JPG, PNG ou WebP.')
            event.target.value = ''
            return
        }

        if (previewFoto) {
            URL.revokeObjectURL(previewFoto)
        }

        setFoto(arquivo)
        setPreviewFoto(URL.createObjectURL(arquivo))
    }

    // Remove a foto selecionada
    function removerFoto() {
        if (previewFoto) {
            URL.revokeObjectURL(previewFoto)
        }

        setFoto(null)
        setPreviewFoto('')
    }

    // Cadastra uma nova quadra e envia sua foto
    async function cadastrarQuadra(event) {
        event.preventDefault()

        try {
            setSalvando(true)
            setErro('')

            const token = localStorage.getItem('token')

            // Primeiro cadastra a quadra
            const resposta = await fetch(`${url}/quadras`, {
                method: 'POST',
                headers: {
                    'Content-Type': 'application/json',
                    Authorization: `Bearer ${token}`
                },
                body: JSON.stringify({
                    descricao: descricao,
                    arena: {
                        id: arena.id
                    },
                    status: {
                        id: Number(statusId)
                    }
                })
            })

            if (!resposta.ok) {
                const mensagem = await resposta.text()

                throw new Error(
                    mensagem || 'Não foi possível cadastrar a quadra.'
                )
            }

            const novaQuadra = await resposta.json()

            // Depois envia a foto para o Azure
            if (foto) {
                const formularioFoto = new FormData()

                formularioFoto.append('arquivo', foto)

                const respostaFoto = await fetch(
                    `${url}/quadras/${novaQuadra.id}/foto`,
                    {
                        method: 'POST',
                        headers: {
                            Authorization: `Bearer ${token}`
                        },
                        body: formularioFoto
                    }
                )

                if (!respostaFoto.ok) {
                    const mensagem = await respostaFoto.text()

                    throw new Error(
                        mensagem || 'A quadra foi cadastrada, mas houve erro ao enviar a foto.'
                    )
                }
            }

            setDescricao('')
            removerFoto()
            setMostrarCadastro(false)

            await carregarQuadras()

            alert('Quadra cadastrada com sucesso!')

        } catch (error) {
            setErro(error.message)
        } finally {
            setSalvando(false)
        }
    }

    return (
        <div className="pagina-quadras">

            {/* Cabeçalho da arena */}

            <div className="cabecalho-quadras">
                <div>
                    <h1>{arena?.nome}</h1>
                    <p>Gerenciamento das quadras desta arena.</p>
                </div>

                <button
                    type="button"
                    className="botao-voltar-quadras"
                    onClick={voltar}
                >
                    Voltar para Minhas Arenas
                </button>
            </div>

            {/* Cabeçalho da lista */}

            <div className="cabecalho-quadras">
                <div>
                    <h2>Quadras cadastradas</h2>
                    <p>Gerencie as quadras deste estabelecimento.</p>
                </div>

                <button
                    type="button"
                    onClick={() => {
                        setErro('')
                        setMostrarCadastro(!mostrarCadastro)
                    }}
                >
                    {mostrarCadastro ? 'Cancelar' : '+ Cadastrar Quadra'}
                </button>
            </div>

            {/* Formulário de cadastro */}

            {mostrarCadastro && (
                <form
                    className="formulario-quadra"
                    onSubmit={cadastrarQuadra}
                >
                    <h3>Nova Quadra</h3>

                    <label>Nome ou descrição da quadra</label>

                    <input
                        type="text"
                        value={descricao}
                        onChange={(e) => setDescricao(e.target.value)}
                        placeholder="Ex.: Quadra Society 1"
                        required
                    />

                    <label>Status da quadra</label>

                    <select
                        value={statusId}
                        onChange={(e) => setStatusId(e.target.value)}
                        required
                    >
                        <option value="">Selecione o status</option>

                        {statusQuadras.map(status => (
                            <option key={status.id} value={status.id}>
                                {status.descricao}
                            </option>
                        ))}
                    </select>

                    <div className="campo-quadra">
                        <label>Foto da quadra</label>

                        <input
                            type="file"
                            accept="image/jpeg,image/png,image/webp"
                            onChange={selecionarFoto}
                        />

                        {previewFoto && (
                            <div className="preview-foto-quadra">
                                <img
                                    src={previewFoto}
                                    alt="Prévia da quadra"
                                />

                                <button
                                    type="button"
                                    onClick={removerFoto}
                                >
                                    Remover foto
                                </button>
                            </div>
                        )}
                    </div>

                    {erro && (
                        <p className="erro-quadras">{erro}</p>
                    )}

                    <button
                        type="submit"
                        disabled={salvando || !statusId}
                    >
                        {salvando ? 'Salvando...' : 'Salvar Quadra'}
                    </button>
                </form>
            )}

            {/* Mensagem de erro */}

            {erro && !mostrarCadastro && (
                <p className="erro-quadras">{erro}</p>
            )}

            {/* Listagem das quadras */}

            {carregando ? (
                <p>Carregando quadras...</p>
            ) : quadras.length === 0 ? (
                <div className="quadras-vazias">
                    <h3>Nenhuma quadra cadastrada</h3>
                    <p>Cadastre a primeira quadra desta arena.</p>
                </div>
            ) : (
                <div className="lista-quadras">

                    {quadras.map(quadra => (
                        <div className="card-quadra" key={quadra.id}>

                            {quadra.fotoUrl && (
                                <img
                                    src={quadra.fotoUrl}
                                    alt={`Foto da ${quadra.descricao}`}
                                    className="foto-card-quadra"
                                />
                            )}

                            <h3>{quadra.descricao}</h3>

                            <span className="status-quadra">
                                {quadra.status?.descricao || 'Não informado'}
                            </span>

                        </div>
                    ))}

                </div>
            )}

        </div>
    )
}

export default Quadra
