
import { useEffect, useState } from 'react'
import './Quadra.css'
import Disponibilidade from './Disponibilidade'
import BloqueioQuadra from './BloqueioQuadra'

const url = 'https://locasport-api-b8c2gagrd8hqhmc9.southafricanorth-01.azurewebsites.net'

const diasSemana = [
    { nome: 'Segunda-feira', valor: 'SEGUNDA_FEIRA' },
    { nome: 'Terça-feira', valor: 'TERCA_FEIRA' },
    { nome: 'Quarta-feira', valor: 'QUARTA_FEIRA' },
    { nome: 'Quinta-feira', valor: 'QUINTA_FEIRA' },
    { nome: 'Sexta-feira', valor: 'SEXTA_FEIRA' },
    { nome: 'Sábado', valor: 'SABADO' },
    { nome: 'Domingo', valor: 'DOMINGO' }
]

function criarDiasIniciais() {
    return diasSemana.map(dia => ({
        ...dia,
        ativo: false,
        horaInicio: '08:00',
        horaFim: '22:00',
        preco: ''
    }))
}

function obterUsuarioId(token) {
    try {
        const partes = token.split('.')
        const payload = partes[1]
            .replace(/-/g, '+')
            .replace(/_/g, '/')

        const dados = JSON.parse(
            atob(payload.padEnd(Math.ceil(payload.length / 4) * 4, '='))
        )

        const usuarioId = Number(dados.sub)

        if (!Number.isInteger(usuarioId) || usuarioId <= 0) {
            throw new Error()
        }

        return usuarioId
    } catch {
        throw new Error('Não foi possível identificar o usuário autenticado.')
    }
}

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

    const [taxaPersonalizada, setTaxaPersonalizada] = useState('')

    const [diasConfigurados, setDiasConfigurados] = useState(
        criarDiasIniciais
    )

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
            setTaxaPersonalizada('')
            setDiasConfigurados(criarDiasIniciais())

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

    function atualizarDia(index, campo, valor) {
        setDiasConfigurados(diasAtuais =>
            diasAtuais.map((dia, i) =>
                i === index
                    ? { ...dia, [campo]: valor }
                    : dia
            )
        )
    }

    function validarFormulario() {
        if (!descricao.trim()) {
            throw new Error('Informe o nome ou a descrição da quadra.')
        }

        if (!statusId) {
            throw new Error('Selecione o status da quadra.')
        }

        if (taxaPersonalizada !== '') {
            const taxa = Number(taxaPersonalizada)

            if (!Number.isFinite(taxa) || taxa < 0 || taxa > 100) {
                throw new Error(
                    'A taxa personalizada deve estar entre 0% e 100%.'
                )
            }
        }

        const diasAtivos = diasConfigurados.filter(dia => dia.ativo)

        if (diasAtivos.length === 0) {
            throw new Error(
                'Selecione pelo menos um dia de funcionamento.'
            )
        }

        for (const dia of diasAtivos) {
            if (!dia.horaInicio || !dia.horaFim) {
                throw new Error(`Informe os horários de ${dia.nome}.`)
            }

            if (dia.horaInicio >= dia.horaFim) {
                throw new Error(
                    `O horário final de ${dia.nome} deve ser posterior ao inicial.`
                )
            }

            if (
                dia.preco === '' ||
                !Number.isFinite(Number(dia.preco)) ||
                Number(dia.preco) <= 0
            ) {
                throw new Error(`Informe um preço válido para ${dia.nome}.`)
            }
        }
    }

    async function enviarDados(endpoint, token, dados) {
        const resposta = await fetch(`${url}${endpoint}`, {
            method: 'POST',
            headers: {
                'Content-Type': 'application/json',
                Authorization: `Bearer ${token}`
            },
            body: JSON.stringify(dados)
        })

        if (!resposta.ok) {
            const mensagem = await resposta.text()

            throw new Error(
                mensagem || `Não foi possível salvar os dados em ${endpoint}.`
            )
        }

        return resposta.json()
    }

    async function salvarHorariosEPrecos(quadraId, token, usuarioId) {
        const diasAtivos = diasConfigurados.filter(dia => dia.ativo)

        for (const dia of diasAtivos) {

            await enviarDados('/disponibilidades', token, {
                dia_semana: dia.valor,
                hora_Inicio: dia.horaInicio,
                horaFim: dia.horaFim,
                disponivel: true,
                quadra: {
                    id: quadraId
                }
            })

            await enviarDados(`/tarifas/usuario/${usuarioId}`, token, {
                diaSemana: dia.valor,
                hora_Inicio: dia.horaInicio,
                horaFim: dia.horaFim,
                valor: Number(dia.preco),
                quadra: {
                    id: quadraId
                }
            })
        }
    }

    async function cadastrarQuadra(event) {
        event.preventDefault()

        try {
            setSalvando(true)
            setErro('')

            validarFormulario()

            const token = localStorage.getItem('token')
            const usuarioId = obterUsuarioId(token)

            const resposta = await fetch(`${url}/quadras`, {
                method: 'POST',
                headers: {
                    'Content-Type': 'application/json',
                    Authorization: `Bearer ${token}`
                },
                body: JSON.stringify({
                    descricao: descricao.trim(),
                    arena: {
                        id: arena.id
                    },
                    status: {
                        id: Number(statusId)
                    },
                    percentualTaxaReserva:
                        taxaPersonalizada === ''
                            ? null
                            : Number(taxaPersonalizada)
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

            await salvarHorariosEPrecos(
                novaQuadra.id,
                token,
                usuarioId
            )

            setDescricao('')
            setTaxaPersonalizada('')
            setDiasConfigurados(criarDiasIniciais())
            removerFoto()
            setMostrarCadastro(false)

            await carregarQuadras()

            alert('Quadra, horários e preços cadastrados com sucesso!')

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

                    <div className="campo-quadra">
                        <label>Nome ou descrição da quadra</label>

                        <input
                            type="text"
                            value={descricao}
                            onChange={e => setDescricao(e.target.value)}
                            placeholder="Ex.: Quadra Society 1"
                            required
                        />
                    </div>

                    <div className="campo-quadra">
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
                    </div>

                    <div className="configuracao-taxa-quadra">
                        <h3>Taxa de reserva</h3>

                        <p>
                            Taxa padrão da arena:{' '}
                            <strong>
                                {Number(arena?.percentualTaxaReserva || 0)
                                    .toLocaleString('pt-BR')}%
                            </strong>
                        </p>

                        <div className="campo-quadra">
                            <label>Taxa personalizada desta quadra (%)</label>

                            <input
                                type="number"
                                min="0"
                                max="100"
                                step="0.01"
                                value={taxaPersonalizada}
                                onChange={e => setTaxaPersonalizada(e.target.value)}
                                placeholder="Deixe vazio para usar a taxa da arena"
                            />

                            <small>
                                Se não preencher, será utilizada a taxa padrão da arena.
                            </small>
                        </div>
                    </div>

                    <div className="configuracao-horarios-quadra">
                        <h3>Preços e horários de funcionamento</h3>

                        <p>
                            Selecione os dias de funcionamento e informe
                            os horários e preços de cada dia.
                        </p>

                        {diasConfigurados.map((dia, index) => (
                            <div className="dia-configuracao-quadra" key={dia.valor}>
                                <label className="selecao-dia-quadra">
                                    <input
                                        type="checkbox"
                                        checked={dia.ativo}
                                        onChange={e =>
                                            atualizarDia(
                                                index,
                                                'ativo',
                                                e.target.checked
                                            )
                                        }
                                    />

                                    <strong>{dia.nome}</strong>
                                </label>

                                {dia.ativo && (
                                    <div className="campos-dia-quadra">
                                        <div className="campo-quadra">
                                            <label>Horário de abertura</label>

                                            <input
                                                type="time"
                                                value={dia.horaInicio}
                                                onChange={e =>
                                                    atualizarDia(
                                                        index,
                                                        'horaInicio',
                                                        e.target.value
                                                    )
                                                }
                                                required
                                            />
                                        </div>

                                        <div className="campo-quadra">
                                            <label>Horário de fechamento</label>

                                            <input
                                                type="time"
                                                value={dia.horaFim}
                                                onChange={e =>
                                                    atualizarDia(
                                                        index,
                                                        'horaFim',
                                                        e.target.value
                                                    )
                                                }
                                                required
                                            />
                                        </div>

                                        <div className="campo-quadra">
                                            <label>Preço do período (R$)</label>

                                            <input
                                                type="number"
                                                min="0.01"
                                                step="0.01"
                                                value={dia.preco}
                                                onChange={e =>
                                                    atualizarDia(
                                                        index,
                                                        'preco',
                                                        e.target.value
                                                    )
                                                }
                                                placeholder="Ex.: 120.00"
                                                required
                                            />
                                        </div>
                                    </div>
                                )}
                            </div>
                        ))}
                    </div>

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
                        {salvando
                            ? 'Salvando quadra, horários e preços...'
                            : 'Salvar Quadra'}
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
                                    <th>Taxa de reserva</th>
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
                                            {quadra.percentualTaxaReserva != null
                                                ? `${quadra.percentualTaxaReserva}% (personalizada)`
                                                : `${arena?.percentualTaxaReserva ?? 0}% (arena)`}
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
