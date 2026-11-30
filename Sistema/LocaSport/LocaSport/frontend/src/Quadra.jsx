
import './AcompanhamentoReservas.css'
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

function normalizarCampo(valor) {
    return String(valor ?? '')
        .toLowerCase()
        .replace(/_/g, '')
}

function obterCampo(objeto, ...nomes) {
    if (!objeto) return undefined

    const chave = Object.keys(objeto).find(chaveObjeto =>
        nomes.some(nome => normalizarCampo(chaveObjeto) === normalizarCampo(nome))
    )

    return chave ? objeto[chave] : undefined
}

function nomeDia(valor) {
    const dia = diasSemana.find(
        item => normalizarCampo(item.valor) === normalizarCampo(valor)
    )

    return dia?.nome || valor || 'Dia não informado'
}

function formatarHorario(valor) {
    if (!valor) return '--:--'
    return String(valor).substring(0, 5)
}

function formatarPreco(valor) {
    if (valor == null || valor === '') return 'Preço não informado'

    return Number(valor).toLocaleString('pt-BR', {
        style: 'currency',
        currency: 'BRL'
    })
}

function Quadra({ arena, voltar, acaoInicial }) {

    const [quadras, setQuadras] = useState([])
    const [busca, setBusca] = useState('')
    const [statusQuadras, setStatusQuadras] = useState([])
    const [detalhesQuadras, setDetalhesQuadras] = useState({})

    const [carregando, setCarregando] = useState(false)
    const [mostrarCadastro, setMostrarCadastro] = useState(false)
    const [salvando, setSalvando] = useState(false)

    const [descricao, setDescricao] = useState('')
    const [excluindoId, setExcluindoId] = useState(null)
    const [avisoExclusao, setAvisoExclusao] = useState('')
    const [modalidade, setModalidade] = useState('')
    const [modalidadeEdicao, setModalidadeEdicao] = useState('')
    const [statusEdicao, setStatusEdicao] = useState('')
    const [salvandoModalidade, setSalvandoModalidade] = useState(false)
    const [resultadoModalidade, setResultadoModalidade] = useState(null)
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

    async function carregarDetalhesQuadras(listaQuadras, token) {
        try {
            const respostaDisponibilidades = await fetch(
                `${url}/disponiveis`,
                {
                    headers: {
                        Authorization: `Bearer ${token}`
                    }
                }
            )

            let disponibilidades = []

            if (respostaDisponibilidades.ok) {
                disponibilidades = await respostaDisponibilidades.json()
            }

            const detalhes = {}

            await Promise.all(
                listaQuadras.map(async quadra => {
                    let tarifas = []

                    try {
                        const respostaTarifas = await fetch(
                            `${url}/tarifas/quadra/${quadra.id}`,
                            {
                                headers: {
                                    Authorization: `Bearer ${token}`
                                }
                            }
                        )

                        if (respostaTarifas.ok) {
                            tarifas = await respostaTarifas.json()
                        }
                    } catch {
                        tarifas = []
                    }

                    const disponibilidadesDaQuadra = disponibilidades.filter(
                        disponibilidade => {
                            const idQuadra = obterCampo(
                                disponibilidade.quadra,
                                'id'
                            )

                            return Number(idQuadra) === Number(quadra.id)
                        }
                    )

                    detalhes[quadra.id] = {
                        disponibilidades: disponibilidadesDaQuadra,
                        tarifas: Array.isArray(tarifas) ? tarifas : []
                    }
                })
            )

            setDetalhesQuadras(detalhes)

        } catch (error) {
            console.error('Erro ao carregar horários das quadras:', error)
            setDetalhesQuadras({})
        }
    }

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
            await carregarDetalhesQuadras(dados, token)

        } catch (error) {
            setErro(error.message)
        } finally {
            setCarregando(false)
        }
    }


    async function excluirQuadra(quadra) {
        if (excluindoId != null) return
        const confirmar = window.confirm(
            `Excluir "${quadra.descricao}" da lista? O histórico será preservado.`
        )

        if (!confirmar) return

        setErro('')
        setAvisoExclusao('')
        setExcluindoId(quadra.id)

        try {
            const token = localStorage.getItem('token')

            const resposta = await fetch(
                `${url}/quadras/${quadra.id}/excluir`,
                {
                    method: 'DELETE',
                    headers: {
                        Authorization: `Bearer ${token}`
                    }
                }
            )

            if (!resposta.ok) {
                const problema = await resposta.json().catch(() => null)
                throw new Error(problema?.detail || 'Não foi possível excluir a quadra. Tente novamente.')
            }

            setQuadras(atuais =>
                atuais.filter(item => item.id !== quadra.id)
            )

            setDetalhesQuadras(atuais => {
                const novos = { ...atuais }
                delete novos[quadra.id]
                return novos
            })

            setAvisoExclusao(`“${quadra.descricao}” foi removida da lista.`)

        } catch (error) {
            setErro(error.message)
        } finally {
            setExcluindoId(null)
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
            setBusca('')
            setDetalhesQuadras({})
            setStatusQuadras([])
            setStatusId('')
            setDescricao('')
            setModalidade('')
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

            // Cadastro da disponibilidade
            await enviarDados('/disponibilidades', token, {
                Dia_semana: dia.valor,
                Hora_Inicio: dia.horaInicio,
                HoraFim: dia.horaFim,
                disponivel: true,
                quadra: {
                    id: quadraId
                }
            })

            // Cadastro da tarifa
            await enviarDados(`/tarifas/usuario/${usuarioId}`, token, {
                diaSemana: dia.valor,
                Hora_Inicio: dia.horaInicio,
                HoraFim: dia.horaFim,
                Valor: Number(dia.preco),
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
                    modalidade: modalidade.trim() || null,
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
            setModalidade('')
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

    function renderizarHorarios(quadraId) {
        const dados = detalhesQuadras[quadraId]
        const disponibilidades = dados?.disponibilidades || []

        if (!dados) {
            return <span className="informacao-quadra-vazia">Carregando...</span>
        }

        if (disponibilidades.length === 0) {
            return <span className="informacao-quadra-vazia">Não configurado</span>
        }

        return (
            <ul className="lista-informacoes-quadra">
                {disponibilidades.map((item, index) => {
                    const dia = item.Dia_semana ?? item.dia_semana
                    const inicio = item.Hora_Inicio ?? item.hora_Inicio ?? item.horaInicio
                    const fim = item.HoraFim ?? item.horaFim ?? item.hora_fim

                    return (
                        <li key={item.id ?? index}>
                            <strong>{nomeDia(dia)}</strong>
                            <span>
                                {formatarHorario(inicio)} às {formatarHorario(fim)}
                            </span>
                        </li>
                    )
                })}
            </ul>
        )
    }

    function renderizarPrecos(quadraId) {
        const dados = detalhesQuadras[quadraId]
        const tarifas = dados?.tarifas || []

        if (!dados) {
            return <span className="informacao-quadra-vazia">Carregando...</span>
        }

        if (tarifas.length === 0) {
            return <span className="informacao-quadra-vazia">Não configurado</span>
        }

        return (
            <ul className="lista-informacoes-quadra">
                {tarifas.map((tarifa, index) => {
                    const dia =
                        tarifa.diaSemana ??
                        tarifa.dia_semana ??
                        tarifa.Dia_semana

                    const inicio =
                        tarifa.Hora_Inicio ??
                        tarifa.hora_Inicio ??
                        tarifa.horaInicio

                    const fim =
                        tarifa.HoraFim ??
                        tarifa.horaFim ??
                        tarifa.hora_fim

                    const valor =
                        tarifa.Valor ??
                        tarifa.valor

                    return (
                        <li key={tarifa.id ?? index}>
                            <strong>{nomeDia(dia)}</strong>
                            <span>
                                {formatarHorario(inicio)} às {formatarHorario(fim)}
                            </span>
                            <span className="preco-informacao-quadra">
                                {formatarPreco(valor)}
                            </span>
                        </li>
                    )
                })}
            </ul>
        )
    }

    const [interdicao, setInterdicao] = useState(null)
    const [motivoInterdicao, setMotivoInterdicao] = useState('')

    async function salvarDadosQuadra(event, confirmar = false) {
        event.preventDefault()
        if (salvandoModalidade) return
        const dados = { modalidade: modalidadeEdicao.trim() }
        if (statusEdicao && statusEdicao !== String(quadraSelecionada.status?.id ?? '')) {
            dados.status = { id: Number(statusEdicao) }
        }
        setSalvandoModalidade(true)
        setResultadoModalidade(null)
        try {
            const token = localStorage.getItem('token')
            const endpoint = `${url}/quadras/${quadraSelecionada.id}`
            const vaiInterditar = dados.status && statusQuadras.some(status =>
                status.id === dados.status.id && status.descricao?.trim().toLowerCase() === 'interditada')
            if (vaiInterditar && !confirmar) {
                const impacto = await fetch(`${endpoint}/impacto-interdicao`, { headers: { Authorization: `Bearer ${token}` } })
                if (!impacto.ok) throw new Error('Não foi possível consultar as reservas afetadas.')
                setInterdicao(await impacto.json())
                setMotivoInterdicao('')
                return
            }
            if (vaiInterditar) {
                dados.motivoInterdicao = motivoInterdicao.trim()
                dados.quantidade = interdicao.reservasAfetadas
            }
            const resposta = await fetch(endpoint, {
                method: 'PUT',
                headers: {
                    'Content-Type': 'application/json',
                    Authorization: `Bearer ${token}`
                },
                body: JSON.stringify(dados)
            })
            if (resposta.status === 409) {
                setInterdicao(null)
                throw new Error('O número de reservas mudou. Consulte o impacto e confirme novamente.')
            }
            if (!resposta.ok) throw new Error('Não foi possível salvar os dados da quadra.')
            setInterdicao(null)
            const atualizada = await resposta.json()
            setQuadras(anteriores => anteriores.map(q => q.id === atualizada.id ? atualizada : q))
            setQuadraSelecionada(atualizada)
            setResultadoModalidade({ texto: 'Dados da quadra salvos.' })
        } catch (falha) {
            setResultadoModalidade({ texto: falha.message, erro: true })
        } finally {
            setSalvandoModalidade(false)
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
                dadosQuadra={
                    <>
                    <form className="formulario-disponibilidade dados-disponibilidade" onSubmit={salvarDadosQuadra}>
                        <h3>Dados da quadra</h3>
                        <div className="campos-dados-disponibilidade">
                            <label className="campo-disponibilidade">
                                Modalidade
                                <input value={modalidadeEdicao} maxLength={80} disabled={salvandoModalidade}
                                    onChange={e => setModalidadeEdicao(e.target.value)} />
                            </label>
                            <label className="campo-disponibilidade">
                                Status da quadra
                                <select value={statusEdicao} disabled={salvandoModalidade || !statusQuadras.length}
                                    onChange={e => setStatusEdicao(e.target.value)}>
                                    <option value="" disabled>Selecione o status</option>
                                    {statusQuadras.filter(status => ['ativa', 'inativa', 'interditada']
                                        .includes(status.descricao?.trim().toLowerCase())).map(status => (
                                        <option key={status.id} value={String(status.id)}>{status.descricao}</option>
                                    ))}
                                </select>
                            </label>
                        </div>
                        {resultadoModalidade && <p className="retorno-disponibilidade" role={resultadoModalidade.erro ? 'alert' : 'status'}>
                            {resultadoModalidade.texto}
                        </p>}
                        <button className="disponibilidade-primario" type="submit" disabled={salvandoModalidade}>
                            {salvandoModalidade ? 'Salvando…' : 'Salvar dados da quadra'}
                        </button>
                    </form>
                    {interdicao && <div className="fundo-dialogo-reserva" role="presentation">
                        <form className="dialogo-reserva" role="dialog" aria-modal="true" aria-label="Interditar quadra"
                            onSubmit={event => salvarDadosQuadra(event, true)}>
                            <h3>Interditar quadra?</h3>
                            <p>Reservas futuras afetadas: <strong>{interdicao.reservasAfetadas}</strong>.</p>
                            <p>As reservas afetadas serão canceladas, os clientes serão notificados e as taxas pagas serão encaminhadas para estorno.</p>
                            <label>Motivo da interdição
                                <textarea required maxLength={500} value={motivoInterdicao} disabled={salvandoModalidade}
                                    onChange={event => setMotivoInterdicao(event.target.value)} />
                            </label>
                            {resultadoModalidade?.erro && <p role="alert">{resultadoModalidade.texto}</p>}
                            <div className="acoes-relatorios">
                                <button type="button" disabled={salvandoModalidade} onClick={() => setInterdicao(null)}>Voltar</button>
                                <button type="submit" disabled={salvandoModalidade || !motivoInterdicao.trim()}>
                                    {salvandoModalidade ? 'Interditando…' : 'Confirmar interdição'}
                                </button>
                            </div>
                        </form>
                    </div>}
                    </>
                }
            />
        )
    }

    const normalizarNome = valor => (valor || '').normalize('NFD').replace(/\p{M}/gu, '').toLowerCase()
    const termo = normalizarNome(busca.trim())
    const quadrasFiltradas = termo ? quadras.filter(quadra => normalizarNome(quadra.descricao).includes(termo)) : quadras

    return (
        <div className="pagina-quadras">

            <header className="cabecalho-quadras">
                <div>
                    <h1>Quadras</h1>
                    <p>{[arena?.nome, !carregando && `${quadras.length} ${quadras.length === 1 ? 'quadra cadastrada' : 'quadras cadastradas'}`].filter(Boolean).join(' · ')}</p>
                </div>
                <div className="comandos-quadras">
                    <button type="button" className="botao-voltar-quadras" onClick={voltar}>
                        ‹ Minhas Arenas
                    </button>
                    <button type="button" aria-expanded={mostrarCadastro} onClick={() => {
                        setErro('')
                        setAvisoExclusao('')
                        setMostrarCadastro(valor => !valor)
                    }}>
                        {mostrarCadastro ? 'Cancelar cadastro' : '+ Nova quadra'}
                    </button>
                </div>
            </header>

            {quadras.length > 0 && (
                <label className="busca-quadras">
                    <span>Buscar por nome</span>
                    <input type="search" placeholder="Nome da quadra" value={busca}
                        onChange={evento => setBusca(evento.target.value)} />
                </label>
            )}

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
                        <label htmlFor="modalidade-cadastro">Modalidade</label>
                        <input id="modalidade-cadastro" value={modalidade} maxLength={80}
                            onChange={e => setModalidade(e.target.value)} />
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
                <p className="erro-quadras" role="alert">{erro}</p>
            )}
            {!!avisoExclusao && <p className="aviso-exclusao-quadra" role="status">{avisoExclusao}</p>}

            {carregando ? (
                <p>Carregando quadras...</p>
            ) : quadras.length === 0 ? (
                <div className="quadras-vazias">
                    <h3>Nenhuma quadra cadastrada</h3>
                    <p>Cadastre a primeira quadra desta arena.</p>
                </div>
            ) : quadrasFiltradas.length === 0 ? (
                <p className="quadras-vazias" role="status">Nenhuma quadra encontrada para “{busca.trim()}”.</p>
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
                                    <th>Horários</th>
                                    <th>Preços</th>
                                    <th>Taxa de reserva</th>
                                    <th>Status</th>
                                    <th>Ações</th>
                                </tr>
                            </thead>

                            <tbody>
                                {quadrasFiltradas.map(quadra => (
                                    <tr key={quadra.id}>
                                        <td className="celula-identificacao-quadra">
                                            <div className="identificacao-quadra">
                                                {quadra.fotoUrl && (
                                                    <img src={quadra.fotoUrl} alt="" className="foto-tabela-quadra" />
                                                )}
                                                <div>
                                                    <strong>{quadra.descricao}</strong>
                                                    {quadra.modalidade && <div className="modalidade-tabela-quadra">{quadra.modalidade}</div>}
                                                </div>
                                            </div>
                                        </td>

                                        <td data-rotulo="Horários">
                                            {renderizarHorarios(quadra.id)}
                                        </td>

                                        <td data-rotulo="Preços">
                                            {renderizarPrecos(quadra.id)}
                                        </td>

                                        <td data-rotulo="Taxa de reserva">
                                            {quadra.percentualTaxaReserva != null
                                                ? `${quadra.percentualTaxaReserva}% (personalizada)`
                                                : `${arena?.percentualTaxaReserva ?? 0}% (arena)`}
                                        </td>

                                        <td data-rotulo="Status">
                                            <span className={`status-quadra ${quadra.status?.descricao?.toLowerCase() === 'ativa' ? 'status-quadra-ativa' : ''}`}>
                                                {quadra.status?.descricao || 'Não informado'}
                                            </span>
                                        </td>

                                        <td className="celula-acoes-quadra">
                                            <div className="acoes-tabela-quadra">
                                                <button
                                                    type="button"
                                                    onClick={() => {
                                                        setQuadraSelecionada(quadra)
                                                        setGerenciarBloqueios(false)
                                                        setModalidadeEdicao(quadra.modalidade || '')
                                                        setStatusEdicao(String(quadra.status?.id ?? ''))
                                                        setResultadoModalidade(null)
                                                    }}
                                                >
                                                    Gerenciar quadra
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


                                                <button
                                                    type="button"
                                                    className="botao-excluir-quadra"
                                                    disabled={excluindoId != null}
                                                    onClick={() => excluirQuadra(quadra)}
                                                >
                                                    {excluindoId === quadra.id ? 'Excluindo…' : 'Excluir quadra'}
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
