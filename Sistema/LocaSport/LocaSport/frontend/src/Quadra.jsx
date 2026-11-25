
import { useEffect, useState } from 'react'
import './Quadra.css'
import Disponibilidade from './Disponibilidade'
import BloqueioQuadra from './BloqueioQuadra'

const url = 'https://locasport-api-b8c2gagrd8hqhmc9.southafricanorth-01.azurewebsites.net'

function Quadra({ arena, voltar, acaoInicial }) {

    const [quadras, setQuadras] = useState([])
    const [statusQuadras, setStatusQuadras] = useState([])

    const [carregando, setCarregando] = useState(false)
    const [mostrarCadastro, setMostrarCadastro] = useState(false)
    const [salvando, setSalvando] = useState(false)

    const [descricao, setDescricao] = useState('')
    const [statusId, setStatusId] = useState('')
    const [gerenciarBloqueios, setGerenciarBloqueios] = useState(false)

    const [erro, setErro] = useState('')

    const [foto, setFoto] = useState(null)
    const [previewFoto, setPreviewFoto] = useState('')

    const [quadraSelecionada, setQuadraSelecionada] = useState(null)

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

    useEffect(() => {
        if (arena?.id) {
            setQuadras([])
            setStatusQuadras([])
            setStatusId('')
            setDescricao('')
            setMostrarCadastro(false)
            setQuadraSelecionada(null)
            setGerenciarBloqueios(false)

            carregarQuadras()
            carregarStatus()
        }
    }, [arena?.id])

    useEffect(() => {
        setMostrarCadastro(acaoInicial === 'cadastrar')
    }, [acaoInicial])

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

    function removerFoto() {
        if (previewFoto) {
            URL.revokeObjectURL(previewFoto)
        }

        setFoto(null)
        setPreviewFoto('')
    }

    async function cadastrarQuadra(event) {
        event.preventDefault()

        try {
            setSalvando(true)
            setErro('')

            const token = localStorage.getItem('token')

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

    if (quadraSelecionada && gerenciarBloqueios) {
        return (
            <BloqueioQuadra
                quadra={quadraSelecionada}
                voltar={() => {
                    setGerenciarBloqueios(false)
                    setQuadraSelecionada(null)
                }}
            />
        )
    }

    if (quadraSelecionada) {
        return (
            <Disponibilidade
                quadra={quadraSelecionada}
                voltar={() => setQuadraSelecionada(null)}
            />
        )
    }

    return (
        <div className="pagina-quadras">

            <div className="cabecalho-quadras">
                <div>
                    <h1>Quadras</h1>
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
                    {mostrarCadastro ? 'Cancelar' : '+ Nova quadra'}
                </button>
            </div>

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
                        onChange={e => setDescricao(e.target.value)}
                        placeholder="Ex.: Quadra Society 1"
                        required
                    />

                    <label>Status da quadra</label>

                    <select
                        value={statusId}
                        onChange={e => setStatusId(e.target.value)}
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

            {erro && !mostrarCadastro && (
                <p className="erro-quadras">{erro}</p>
            )}

            {carregando ? (
                <p>Carregando quadras...</p>
            ) : quadras.length === 0 ? (
                <div className="quadras-vazias">
                    <h3>Nenhuma quadra cadastrada</h3>
                    <p>Cadastre a primeira quadra desta arena.</p>
                </div>
            ) : (
                <>
                    {(acaoInicial === 'horarios' || acaoInicial === 'bloqueios') && (
                        <p className="aviso-acao-rapida">
                            {acaoInicial === 'horarios'
                                ? 'Selecione uma quadra para gerenciar os horários.'
                                : 'Selecione uma quadra para bloquear horários.'}
                        </p>
                    )}

                    <div className="tabela-quadras-container">
                        <table className="tabela-quadras">
                            <thead>
                                <tr>
                                    <th>Quadra</th>
                                    <th>Foto</th>
                                    <th>Status</th>
                                    <th>Ações</th>
                                </tr>
                            </thead>

                            <tbody>
                                {quadras.map(quadra => (
                                    <tr key={quadra.id}>
                                        <td>
                                            <strong>{quadra.descricao}</strong>
                                        </td>

                                        <td>
                                            {quadra.fotoUrl ? (
                                                <img
                                                    src={quadra.fotoUrl}
                                                    alt={`Foto da ${quadra.descricao}`}
                                                    className="foto-tabela-quadra"
                                                />
                                            ) : (
                                                <span className="sem-foto">
                                                    Sem foto
                                                </span>
                                            )}
                                        </td>

                                        <td>
                                            <span className="status-quadra">
                                                {quadra.status?.descricao || 'Não informado'}
                                            </span>
                                        </td>

                                        <td>
                                            <div className="acoes-tabela-quadra">
                                                <button
                                                    type="button"
                                                    onClick={() => {
                                                        setQuadraSelecionada(quadra)
                                                        setGerenciarBloqueios(false)
                                                    }}
                                                >
                                                    Gerenciar horários
                                                </button>

                                                <button
                                                    type="button"
                                                    onClick={() => {
                                                        setQuadraSelecionada(quadra)
                                                        setGerenciarBloqueios(true)
                                                    }}
                                                >
                                                    Gerenciar bloqueios
                                                </button>
                                            </div>
                                        </td>
                                    </tr>
                                ))}
                            </tbody>
                        </table>
                    </div>
                </>
            )}

        </div>
    )
}

export default Quadra
