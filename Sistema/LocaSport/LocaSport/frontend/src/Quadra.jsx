import { consultarQuadrasArena } from './quadrasArena'
import { Aviso, Botao, Campo, Confirmacao, Dialogo, Estados, Paginacao, Status } from './GestaoUI'

import { useCallback, useEffect, useRef, useState } from 'react'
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

function Quadra({ arenaInicial, acaoInicial }) {

    const [quadras, setQuadras] = useState([])
    const [busca, setBusca] = useState('')
    const [statusQuadras, setStatusQuadras] = useState([])
    const [filtroModalidade, setFiltroModalidade] = useState('')
    const [filtroStatus, setFiltroStatus] = useState('')
    const [pagina, setPagina] = useState(1)
    const [arenas, setArenas] = useState([])
    const [filtroArena, setFiltroArena] = useState(arenaInicial)
    const [arenaCadastroId, setArenaCadastroId] = useState(arenaInicial)
    const [editando, setEditando] = useState(false)
    const [descricaoEdicao, setDescricaoEdicao] = useState('')
    const [taxaEdicao, setTaxaEdicao] = useState('')
    const [secaoInicial, setSecaoInicial] = useState('')
    const horariosRef = useRef(null)
    const bloqueiosRef = useRef(null)
    const statusRef = useRef(null)
    const descricaoRef = useRef(null)
    const [confirmacao, setConfirmacao] = useState(null)
    const [cadastroParcial, setCadastroParcial] = useState(false)
    const [cadastroIncerto, setCadastroIncerto] = useState(false)
    const [sairCadastroParcial, setSairCadastroParcial] = useState(false)
    const envio = useRef(false)
    const progressoCadastro = useRef(null)

    const [carregando, setCarregando] = useState(true)
    const [mostrarCadastro, setMostrarCadastro] = useState(acaoInicial === 'cadastrar')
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

    const [erro, setErro] = useState('')

    const [foto, setFoto] = useState(null)
    const [previewFoto, setPreviewFoto] = useState('')

    const [quadraSelecionada, setQuadraSelecionada] = useState(null)

    const [taxaPersonalizada, setTaxaPersonalizada] = useState('')

    const [diasConfigurados, setDiasConfigurados] = useState(
        criarDiasIniciais
    )

    const carregarQuadras = useCallback(async () => {
        try {
            setCarregando(true)
            setErro('')

            const token = localStorage.getItem('token')
            const resposta = await fetch(url + '/arenas', { headers: { Authorization: 'Bearer ' + token } })
            if (!resposta.ok) throw new Error('Não foi possível carregar suas arenas.')
            const vinculadas = await resposta.json()
            setArenas(vinculadas)
            const resultados = await Promise.allSettled(vinculadas.map(async arena => {
                const itens = await consultarQuadrasArena(url, arena.id, token)
                return itens.map(quadra => ({ ...quadra, arena }))
            }))
            setQuadras(resultados.flatMap(resultado => resultado.status === 'fulfilled' ? resultado.value : []))
            const falhas = resultados.filter(resultado => resultado.status === 'rejected').length
            if (falhas) setErro(falhas === vinculadas.length ? 'Não foi possível carregar as quadras.' :
                'Algumas arenas ficaram fora da listagem. Tente novamente para carregar todas.')
        } catch (error) {
            setErro(error.message)
        } finally {
            setCarregando(false)
        }
    }, [])


    function abrirDetalhes(quadra, destino = '') {
        setErro('')
        setQuadraSelecionada(quadra)
        setDescricaoEdicao(quadra.descricao ?? '')
        setModalidadeEdicao(quadra.modalidade ?? '')
        setStatusEdicao(String(quadra.status?.id ?? ''))
        setTaxaEdicao(String(quadra.percentualTaxaReserva ?? ''))
        setResultadoModalidade(null)
        setInterdicao(null)
        setEditando(destino === 'editar' || destino === 'status')
        setSecaoInicial(destino)
    }

    useEffect(() => {
        if (secaoInicial === 'editar') descricaoRef.current?.focus()
        if (secaoInicial === 'status') statusRef.current?.focus()
        if (secaoInicial === 'horarios') horariosRef.current?.scrollIntoView()
        if (secaoInicial === 'bloqueios') bloqueiosRef.current?.scrollIntoView()
    }, [secaoInicial])

    async function excluirQuadra(quadra) {
        if (excluindoId != null) return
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

            setAvisoExclusao(`“${quadra.descricao}” foi removida da lista.`)
            return true

        } catch (error) {
            setErro(error.message)
        } finally {
            setExcluindoId(null)
        }
    }
    const carregarStatus = useCallback(async () => {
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
    }, [])

    useEffect(() => {
        let ativo = true
        Promise.resolve().then(() => {
            if (ativo) {
                carregarQuadras()
                carregarStatus()
            }
        })
        return () => { ativo = false }
    }, [carregarQuadras, carregarStatus])

    useEffect(() => {
        if (!salvando && !cadastroParcial) return
        function avisarSaida(evento) {
            evento.preventDefault()
            evento.returnValue = ''
        }
        window.addEventListener('beforeunload', avisarSaida)
        return () => window.removeEventListener('beforeunload', avisarSaida)
    }, [salvando, cadastroParcial])

    function selecionarFoto(event) {
        const arquivo = event.target.files[0]

        if (!arquivo) return

        if (arquivo.size > 5 * 1024 * 1024) {
            setErro('A imagem não pode ultrapassar 5 MB.')
            event.target.value = ''
            return
        }

        if (!['image/jpeg', 'image/png', 'image/webp'].includes(arquivo.type)) {
            setErro('Utilize uma imagem JPG, PNG ou WebP.')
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
        if (!arenas.some(arena => String(arena.id) === arenaCadastroId)) {
            throw new Error('Selecione a arena da quadra.')
        }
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

        validarDias()
    }

    function validarDias() {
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
        }).catch(() => {
            setCadastroIncerto(true)
            throw new Error('A conexão caiu durante a gravação. Confira os horários e preços da quadra.')
        })

        if (resposta.status >= 500) {
            setCadastroIncerto(true)
            throw new Error('O servidor não confirmou a gravação. Confira os horários e preços da quadra.')
        }
        if (!resposta.ok) {
            const mensagem = await resposta.text()

            throw new Error(
                mensagem || `Não foi possível salvar os dados em ${endpoint}.`
            )
        }

    }


    async function salvarHorariosEPrecos(quadraId, token, usuarioId) {
        const diasAtivos = diasConfigurados.filter(dia => dia.ativo)

        for (const dia of diasAtivos) {

            if (!progressoCadastro.current.disponibilidades.has(dia.valor)) {
                await enviarDados('/disponibilidades', token, {
                    Dia_semana: dia.valor,
                    Hora_Inicio: dia.horaInicio,
                    HoraFim: dia.horaFim,
                    disponivel: true,
                    quadra: {
                        id: quadraId
                    }
                })

                progressoCadastro.current.disponibilidades.add(dia.valor)
            }

            if (progressoCadastro.current.tarifas.has(dia.valor)) continue
            await enviarDados(`/tarifas/usuario/${usuarioId}`, token, {
                diaSemana: dia.valor,
                Hora_Inicio: dia.horaInicio,
                HoraFim: dia.horaFim,
                Valor: Number(dia.preco),
                quadra: {
                    id: quadraId
                }
            })
            progressoCadastro.current.tarifas.add(dia.valor)
        }
    }


    async function cadastrarQuadra(event) {
        event.preventDefault()
        if (envio.current || cadastroIncerto) return
        envio.current = true

        try {
            setSalvando(true)
            setErro('')

            validarFormulario()

            const token = localStorage.getItem('token')
            const usuarioId = obterUsuarioId(token)

            if (!progressoCadastro.current) {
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
                            id: Number(arenaCadastroId)
                        },
                        status: {
                            id: Number(statusId)
                        },
                        percentualTaxaReserva:
                            taxaPersonalizada === ''
                                ? null
                                : Number(taxaPersonalizada)
                    })
                }).catch(() => {
                    setCadastroIncerto(true)
                    throw new Error('A conexão caiu durante o cadastro. Confira a listagem antes de enviar novamente.')
                })

                if (!resposta.ok) {
                    if (resposta.status >= 500) {
                        setCadastroIncerto(true)
                        throw new Error('O servidor não confirmou o cadastro. Confira a listagem antes de enviar novamente.')
                    }
                    const mensagem = await resposta.text()
                    throw new Error(
                        mensagem || 'Não foi possível cadastrar a quadra.'
                    )
                }

                const novaQuadra = await resposta.json().catch(() => null)
                if (novaQuadra?.id == null) {
                    setCadastroIncerto(true)
                    throw new Error('A resposta não confirmou o cadastro. Confira a listagem antes de enviar novamente.')
                }
                progressoCadastro.current = { id: novaQuadra.id, foto: false, disponibilidades: new Set(), tarifas: new Set() }
                setCadastroParcial(true)
            }
            const cadastro = progressoCadastro.current

            if (foto && !cadastro.foto) {
                const formularioFoto = new FormData()
                formularioFoto.append('arquivo', foto)

                const respostaFoto = await fetch(
                    `${url}/quadras/${cadastro.id}/foto`,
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
                cadastro.foto = true
            }

            await salvarHorariosEPrecos(
                cadastro.id,
                token,
                usuarioId
            )

            progressoCadastro.current = null
            setCadastroParcial(false)
            setDescricao('')
            setModalidade('')
            setTaxaPersonalizada('')
            setDiasConfigurados(criarDiasIniciais())
            removerFoto()
            setMostrarCadastro(false)

            await carregarQuadras()

            setAvisoExclusao('Quadra, horários e preços cadastrados com sucesso.')

        } catch (error) {
            setErro(progressoCadastro.current ? 'A quadra foi criada. ' + error.message : error.message)
        } finally {
            envio.current = false
            setSalvando(false)
        }
    }

    const [interdicao, setInterdicao] = useState(null)
    const [motivoInterdicao, setMotivoInterdicao] = useState('')

    async function salvarDadosQuadra(event, confirmar = false) {
        event.preventDefault()
        if (salvandoModalidade) return
        const dados = {}
        const descricaoNova = descricaoEdicao.trim()
        const modalidadeNova = modalidadeEdicao.trim()
        if (descricaoNova !== quadraSelecionada.descricao) dados.descricao = descricaoNova
        if (modalidadeNova !== (quadraSelecionada.modalidade ?? '')) dados.modalidade = modalidadeNova
        if (taxaEdicao !== String(quadraSelecionada.percentualTaxaReserva ?? '')) {
            const taxa = Number(taxaEdicao)
            if (!taxaEdicao.trim() || !Number.isFinite(taxa) || taxa < 0 || taxa > 100) {
                setResultadoModalidade({ erro: true, texto: 'Informe um percentual entre 0 e 100.' })
                return
            }
            dados.percentualTaxaReserva = taxa
        }
        if (statusEdicao && statusEdicao !== String(quadraSelecionada.status?.id ?? '')) {
            dados.status = { id: Number(statusEdicao) }
        }
        if (!Object.keys(dados).length) {
            setEditando(false)
            setSecaoInicial('')
            return
        }
        setSalvandoModalidade(true)
        setResultadoModalidade(null)
        try {
            const token = localStorage.getItem('token')
            const endpoint = `${url}/quadras/${quadraSelecionada.id}`
            const vaiInterditar = dados.status && statusQuadras.some(status =>
                Number(status.id) === dados.status.id && status.descricao?.trim().toLowerCase() === 'interditada')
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
            const respostaQuadra = await resposta.json()
            const atualizada = { ...respostaQuadra, arena: quadraSelecionada.arena }
            setQuadras(anteriores => anteriores.map(q => q.id === atualizada.id ? atualizada : q))
            setQuadraSelecionada(atualizada)
            setResultadoModalidade({ texto: 'Dados da quadra salvos.' })
            setEditando(false)
            setSecaoInicial('')
        } catch (falha) {
            setResultadoModalidade({ texto: falha.message, erro: true })
        } finally {
            setSalvandoModalidade(false)
        }
    }

    if (quadraSelecionada) {
        const taxa = quadraSelecionada.percentualTaxaReserva
        const taxaArena = quadraSelecionada.arena.percentualTaxaReserva
        return <div className="pagina-quadras gestao">
            <header className="cabecalho-quadras">
                <div className="identificacao-quadra">
                    {quadraSelecionada.fotoUrl && <img className="gestao-foto" src={quadraSelecionada.fotoUrl} alt="" />}
                    <div>
                        <h1>{quadraSelecionada.descricao}</h1>
                        <p>{quadraSelecionada.arena.nome} · {quadraSelecionada.modalidade || 'Modalidade não informada'}</p>
                        <Status valor={quadraSelecionada.status?.descricao} />
                    </div>
                </div>
                <div className="gestao-acoes">
                    <Botao variante="secundario" disabled={salvandoModalidade || excluindoId != null} onClick={() => {
                        setQuadraSelecionada(null); setSecaoInicial('')
                    }}>‹ Voltar para quadras</Botao>
                    {!editando && <Botao onClick={() => abrirDetalhes(quadraSelecionada, 'editar')}>Editar quadra</Botao>}
                </div>
            </header>

            <nav className="quadra-atalhos" aria-label="Seções da quadra">
                <a href="#horarios-quadra" onClick={evento => {
                    evento.preventDefault(); horariosRef.current?.scrollIntoView()
                }}>Horários e preços</a>
                <a href="#bloqueios-quadra" onClick={evento => {
                    evento.preventDefault(); bloqueiosRef.current?.scrollIntoView()
                }}>Bloqueios e interdições</a>
            </nav>
            <section className="gestao-resumo">
                <h2>Configurações</h2>
                <p>Taxa de reserva · {taxa == null ? 'Herdada da arena' : 'Personalizada'}
                    {(taxa ?? taxaArena) != null && ' · ' + (taxa ?? taxaArena) + '%'}</p>
                <Botao variante="perigo" disabled={excluindoId != null || salvandoModalidade}
                    onClick={() => setConfirmacao(quadraSelecionada)}>Excluir quadra</Botao>
            </section>
            <Aviso erro>{erro}</Aviso>
            <Aviso erro={resultadoModalidade?.erro}>{resultadoModalidade?.texto}</Aviso>
            {confirmacao && <Confirmacao titulo="Excluir quadra?" rotulo="Excluir quadra"
                mensagem={confirmacao.descricao + ' será removida da lista. O histórico será preservado.'}
                cancelar={() => setConfirmacao(null)} confirmar={async () => {
                    const alvo = confirmacao
                    setConfirmacao(null)
                    if (await excluirQuadra(alvo)) setQuadraSelecionada(null)
                }} />}
            {editando && <div>
                    <form className="quadra-edicao" onSubmit={salvarDadosQuadra}>
                        <h2>Editar dados e configurações</h2>
                        <div className="campos-dados-disponibilidade">
                            <label className="campo-disponibilidade">
                                Nome ou descrição
                                <input ref={descricaoRef} value={descricaoEdicao} required disabled={salvandoModalidade}
                                    onChange={e => setDescricaoEdicao(e.target.value)} />
                            </label>
                            <label className="campo-disponibilidade">
                                Modalidade
                                <input value={modalidadeEdicao} maxLength={80} disabled={salvandoModalidade}
                                    onChange={e => setModalidadeEdicao(e.target.value)} />
                            </label>
                            <label className="campo-disponibilidade">
                                Status da quadra
                                <select ref={statusRef} value={statusEdicao} disabled={salvandoModalidade || !statusQuadras.length}
                                    onChange={e => setStatusEdicao(e.target.value)}>
                                    <option value="" disabled>Selecione o status</option>
                                    {statusQuadras.filter(status => ['ativa', 'inativa', 'interditada']
                                        .includes(status.descricao?.trim().toLowerCase())).map(status => (
                                        <option key={status.id} value={String(status.id)}>{status.descricao}</option>
                                    ))}
                                </select>
                            </label>
                            <label className="campo-disponibilidade">
                                Taxa personalizada (%)
                                <input type="number" min="0" max="100" step="0.01" value={taxaEdicao}
                                    required={taxa != null} disabled={salvandoModalidade} onChange={e => setTaxaEdicao(e.target.value)} />
                            </label>
                        </div>
                        <p className="gestao-contagem">{taxa == null
                            ? 'Deixe a taxa em branco para manter a herança da arena.'
                            : 'A API permite alterar o percentual personalizado. Restaurar a herança ainda não está disponível.'}</p>
                        <div className="gestao-acoes">
                            <Botao variante="secundario" disabled={salvandoModalidade} onClick={() => {
                                setEditando(false); setSecaoInicial(''); setResultadoModalidade(null)
                            }}>Cancelar edição</Botao>
                            <Botao type="submit" disabled={salvandoModalidade}>{salvandoModalidade ? 'Salvando…' : 'Salvar quadra'}</Botao>
                        </div>
                    </form>
                    {interdicao && <Dialogo titulo="Interditar quadra?" cancelar={() => { if (!salvandoModalidade) setInterdicao(null) }}>
                        <form onSubmit={event => salvarDadosQuadra(event, true)}>
                            <p>Reservas futuras afetadas: <strong>{interdicao.reservasAfetadas}</strong>.</p>
                            <p>As reservas afetadas serão canceladas, os clientes serão notificados e as taxas pagas serão encaminhadas para estorno.</p>
                            <label>Motivo da interdição
                                <textarea required maxLength={500} value={motivoInterdicao} disabled={salvandoModalidade}
                                    onChange={event => setMotivoInterdicao(event.target.value)} />
                            </label>
                            {resultadoModalidade?.erro && <p role="alert">{resultadoModalidade.texto}</p>}
                            <div className="gestao-acoes">
                                <Botao variante="secundario" disabled={salvandoModalidade} onClick={() => setInterdicao(null)}>Voltar</Botao>
                                <Botao variante="perigo" type="submit" disabled={salvandoModalidade || !motivoInterdicao.trim()}>
                                    {salvandoModalidade ? 'Interditando…' : 'Confirmar interdição'}
                                </Botao>
                            </div>
                        </form>
                    </Dialogo>}
            </div>}
            <section id="horarios-quadra" ref={horariosRef} className="quadra-secao">
                <h2>Horários e preços</h2>
                <Disponibilidade quadra={quadraSelecionada} embutido />
            </section>
            <section id="bloqueios-quadra" ref={bloqueiosRef} className="quadra-secao">
                <header className="quadra-secao-topo">
                    <h2>Bloqueios e interdições</h2>
                    <Botao variante="secundario" disabled={salvandoModalidade} onClick={() => {
                        if (editando) statusRef.current?.focus()
                        else abrirDetalhes(quadraSelecionada, 'status')
                    }}>Editar status</Botao>
                </header>
                <BloqueioQuadra quadra={quadraSelecionada} embutido />
            </section>
        </div>
    }

    const normalizarNome = valor => (valor || '').normalize('NFD').replace(/\p{M}/gu, '').toLowerCase()
    const termo = normalizarNome(busca.trim())
    const arenaCadastro = arenas.find(item => String(item.id) === arenaCadastroId)
    const modalidades = [...new Set(quadras.map(q => q.modalidade).filter(Boolean))].sort()
    const filtradas = quadras.filter(q => normalizarNome(q.descricao).includes(termo) &&
        (!filtroArena || String(q.arena.id) === filtroArena) &&
        (!filtroModalidade || q.modalidade === filtroModalidade) &&
        (!filtroStatus || String(q.status?.id) === filtroStatus))
    const porPagina = 8
    const paginaAtual = Math.min(pagina, Math.max(1, Math.ceil(filtradas.length / porPagina)))

    return <div className="pagina-quadras gestao">
        {sairCadastroParcial && <Confirmacao titulo="Voltar para a listagem?" rotulo="Conferir quadras" destrutivo={false}
            mensagem="Confira o registro e os horários na listagem antes de repetir o cadastro. As etapas já gravadas permanecem registradas."
            cancelar={() => setSairCadastroParcial(false)} confirmar={() => {
                setSairCadastroParcial(false)
                progressoCadastro.current = null
                setCadastroParcial(false)
                setCadastroIncerto(false)
                setMostrarCadastro(false)
                carregarQuadras()
            }} />}
        <header className="cabecalho-quadras">
            <div><h1>{mostrarCadastro ? 'Cadastrar quadra' : 'Quadras'}</h1>
                <p>Gerencie as quadras das suas arenas.</p></div>
            <div className="gestao-acoes">
                <Botao disabled={salvando || cadastroParcial || (!mostrarCadastro && (carregando || !arenas.length))} aria-expanded={mostrarCadastro} onClick={() => {
                    setErro(''); setAvisoExclusao(''); setCadastroIncerto(false); setArenaCadastroId(filtroArena); setMostrarCadastro(!mostrarCadastro)
                }}>{mostrarCadastro ? 'Cancelar cadastro' : '+ Cadastrar quadra'}</Botao>
            </div>
        </header>
        {mostrarCadastro && !carregando && !arenas.length && <Aviso erro>{erro || 'Cadastre uma arena antes de cadastrar quadras.'}</Aviso>}
        {mostrarCadastro && arenas.length > 0 ? (
                <form
                    className="formulario-quadra"
                    onSubmit={cadastrarQuadra}
                >
                    <fieldset className="quadra-form-secao quadra-form-dados" disabled={salvando || cadastroParcial}>
                        <legend>Dados da quadra</legend>
                        <Campo rotulo="Arena vinculada">
                            <select value={arenaCadastroId} onChange={e => setArenaCadastroId(e.target.value)} required>
                                <option value="">Selecione uma arena</option>
                                {arenas.map(arena => <option key={arena.id} value={String(arena.id)}>{arena.nome}</option>)}
                            </select>
                        </Campo>
                    <div className="campo-quadra">
                        <label htmlFor="descricao-nova-quadra">Nome ou descrição da quadra</label>

                        <input
                            id="descricao-nova-quadra" type="text"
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
                        <label htmlFor="foto-nova-quadra">Foto da quadra</label>

                        <input
                            id="foto-nova-quadra" type="file"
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

                    </fieldset>
                    <fieldset className="quadra-form-secao quadra-form-horarios" disabled={salvando || cadastroParcial}>
                    <legend>Horários e preços</legend>
                        <div className="configuracao-horarios-quadra">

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
                                            <label htmlFor={'horaInicio-' + dia.valor}>Horário de abertura</label>

                                            <input
                                                type="time"
                                                id={'horaInicio-' + dia.valor} value={dia.horaInicio}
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
                                            <label htmlFor={'horaFim-' + dia.valor}>Horário de fechamento</label>

                                            <input
                                                type="time"
                                                id={'horaFim-' + dia.valor} value={dia.horaFim}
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
                                            <label htmlFor={'preco-' + dia.valor}>Preço do período (R$)</label>

                                            <input
                                                type="number"
                                                min="0.01"
                                                step="0.01"
                                                id={'preco-' + dia.valor} value={dia.preco}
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

                    </fieldset>
                    <fieldset className="quadra-form-secao quadra-form-config" disabled={salvando || cadastroParcial}>
                    <legend>Configurações</legend>
                    <div className="campo-quadra">
                        <label htmlFor="status-nova-quadra">Status da quadra</label>

                        <select
                            id="status-nova-quadra" value={statusId}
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
                                {arenaCadastro?.percentualTaxaReserva != null
                                    ? arenaCadastro.percentualTaxaReserva + '%' : '—'}
                            </strong>
                        </p>

                        <div className="campo-quadra">
                            <label htmlFor="taxa-nova-quadra">Taxa personalizada desta quadra (%)</label>

                            <input
                                type="number"
                                min="0"
                                max="100"
                                step="0.01"
                                id="taxa-nova-quadra" value={taxaPersonalizada}
                                onChange={e => setTaxaPersonalizada(e.target.value)}
                                placeholder="Deixe vazio para usar a taxa da arena"
                            />

                            <small>
                                Se não preencher, será utilizada a taxa padrão da arena.
                            </small>
                        </div>
                    </div>

                    </fieldset>
                    <Aviso erro>{erro}</Aviso>
                    <div className="gestao-acoes">
                        {(cadastroIncerto || cadastroParcial) && <Botao variante="secundario" disabled={salvando}
                            onClick={() => setSairCadastroParcial(true)}>Conferir listagem</Botao>}
                        <Botao type="submit" disabled={salvando || cadastroIncerto || !statusId || !arenaCadastroId}>
                            {salvando ? 'Salvando…' : cadastroParcial ? 'Concluir cadastro' : 'Cadastrar quadra'}
                        </Botao>
                    </div>
                </form>
        ) : <>
            <Aviso erro>{erro}</Aviso><Aviso>{avisoExclusao}</Aviso>
            {erro && !carregando && <Botao variante="secundario" onClick={() => { carregarQuadras(); carregarStatus() }}>Tentar novamente</Botao>}
            <div className="gestao-filtros">
                <Campo rotulo="Pesquisar quadra"><input type="search" value={busca} placeholder="Nome ou descrição"
                    onChange={e => { setBusca(e.target.value); setPagina(1) }} /></Campo>
                <Campo rotulo="Arena"><select value={filtroArena} onChange={e => { setFiltroArena(e.target.value); setPagina(1) }}><option value="">Todas as arenas</option>{arenas.map(item => <option key={item.id} value={String(item.id)}>{item.nome}</option>)}</select></Campo>
                <Campo rotulo="Modalidade"><select value={filtroModalidade} onChange={e => { setFiltroModalidade(e.target.value); setPagina(1) }}>
                    <option value="">Todas</option>{modalidades.map(item => <option key={item}>{item}</option>)}
                </select></Campo>
                <Campo rotulo="Status"><select value={filtroStatus} onChange={e => { setFiltroStatus(e.target.value); setPagina(1) }}>
                    <option value="">Todos</option>{statusQuadras.map(item => <option key={item.id} value={item.id}>{item.descricao}</option>)}
                </select></Campo>
            </div>
            {!carregando && <p className="gestao-contagem" role="status">{filtradas.length} {filtradas.length === 1 ? 'quadra' : 'quadras'}</p>}
            <Estados carregando={carregando} vazio={!filtradas.length && (erro ? 'Não foi possível carregar a listagem.' : 'Nenhuma quadra encontrada.')}>
                <div className="tabela-quadras-container">
                    <table className="tabela-quadras">
                        <thead><tr><th>Quadra</th><th>Arena</th><th>Modalidade</th><th>Status</th><th>Ações</th></tr></thead>
                        <tbody>{filtradas.slice((paginaAtual - 1) * porPagina, paginaAtual * porPagina).map(quadra => <tr key={quadra.id}>
                            <td data-rotulo="Quadra"><div className="identificacao-quadra">
                                {quadra.fotoUrl ? <img className="gestao-foto" src={quadra.fotoUrl} alt="" loading="lazy" /> :
                                    <span className="gestao-foto" aria-hidden="true">▦</span>}
                                <strong>{quadra.descricao}</strong>
                            </div></td>
                            <td data-rotulo="Arena">{quadra.arena.nome}</td>
                            <td data-rotulo="Modalidade">{quadra.modalidade || 'Não informada'}</td>
                            <td data-rotulo="Status"><Status valor={quadra.status?.descricao} /></td>
                            <td data-rotulo="Ações"><div className="quadra-acoes-lista">
                                <Botao variante="secundario" onClick={() => abrirDetalhes(quadra, acaoInicial === 'horarios' ||
                                    acaoInicial === 'bloqueios' ? acaoInicial : '')}>Visualizar</Botao>
                                <Botao variante="secundario" onClick={() => abrirDetalhes(quadra, 'editar')}>Editar</Botao>
                                <button type="button" className="quadra-link" onClick={() => abrirDetalhes(quadra, 'horarios')}>Horários</button>
                                <button type="button" className="quadra-link" onClick={() => abrirDetalhes(quadra, 'bloqueios')}>Bloqueios</button>
                            </div></td>
                        </tr>)}</tbody>
                    </table>
                </div>
                <Paginacao pagina={paginaAtual} total={filtradas.length} porPagina={porPagina} navegar={setPagina} />
            </Estados>
        </>}
    </div>
}

export default Quadra
