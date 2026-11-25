
import { useEffect, useState } from 'react'
import './Disponibilidade.css'

const url = 'https://locasport-api-b8c2gagrd8hqhmc9.southafricanorth-01.azurewebsites.net'

const diasSemana = [
    { valor: 'SEGUNDA_FEIRA', nome: 'Segunda-feira' },
    { valor: 'TERCA_FEIRA', nome: 'Terça-feira' },
    { valor: 'QUARTA_FEIRA', nome: 'Quarta-feira' },
    { valor: 'QUINTA_FEIRA', nome: 'Quinta-feira' },
    { valor: 'SEXTA_FEIRA', nome: 'Sexta-feira' },
    { valor: 'SABADO', nome: 'Sábado' },
    { valor: 'DOMINGO', nome: 'Domingo' }
]

function obterUsuarioId(token) {
    try {
        const parte = token.split('.')[1]
        const base64 = parte.replace(/-/g, '+').replace(/_/g, '/')
        const dados = JSON.parse(atob(base64))
        const usuarioId = Number(dados.sub)

        if (!Number.isInteger(usuarioId) || usuarioId <= 0) {
            throw new Error()
        }

        return usuarioId
    } catch {
        throw new Error('Não foi possível identificar o usuário autenticado. Faça login novamente.')
    }
}

function Disponibilidade({ quadra, voltar }) {
    const [disponibilidades, setDisponibilidades] = useState([])
    const [tarifas, setTarifas] = useState([])

    const [diaSemana, setDiaSemana] = useState('SEGUNDA_FEIRA')
    const [horaInicio, setHoraInicio] = useState('08:00')
    const [horaFim, setHoraFim] = useState('22:00')
    const [preco, setPreco] = useState('')

    const [editandoId, setEditandoId] = useState(null)
    const [tarifaEditandoId, setTarifaEditandoId] = useState(null)

    const [carregando, setCarregando] = useState(false)
    const [salvando, setSalvando] = useState(false)
    const [erro, setErro] = useState('')

    function cabecalho(token, json = false) {
        return {
            ...(json ? { 'Content-Type': 'application/json' } : {}),
            Authorization: `Bearer ${token}`
        }
    }

    async function carregarDisponibilidades() {
        try {
            setCarregando(true)
            setErro('')

            const token = localStorage.getItem('token')

            const [respostaDisponibilidades, respostaTarifas] = await Promise.all([
                fetch(`${url}/disponiveis`, {
                    headers: cabecalho(token)
                }),
                fetch(`${url}/tarifas/quadra/${quadra.id}`, {
                    headers: cabecalho(token)
                })
            ])

            if (!respostaDisponibilidades.ok) {
                throw new Error('Erro ao carregar os horários da quadra.')
            }

            if (!respostaTarifas.ok) {
                throw new Error('Erro ao carregar os preços da quadra.')
            }

            const dadosDisponibilidades = await respostaDisponibilidades.json()
            const dadosTarifas = await respostaTarifas.json()

            setDisponibilidades(
                dadosDisponibilidades.filter(
                    item => Number(item.quadra?.id) === Number(quadra.id)
                )
            )

            setTarifas(Array.isArray(dadosTarifas) ? dadosTarifas : [])

        } catch (error) {
            setErro(error.message)
        } finally {
            setCarregando(false)
        }
    }

    useEffect(() => {
        if (quadra?.id) {
            carregarDisponibilidades()
        }
    }, [quadra?.id])

    function limparFormulario() {
        setDiaSemana('SEGUNDA_FEIRA')
        setHoraInicio('08:00')
        setHoraFim('22:00')
        setPreco('')
        setEditandoId(null)
        setTarifaEditandoId(null)
        setErro('')
    }

    function buscarTarifa(item) {
        return tarifas.find(tarifa =>
            tarifa.diaSemana === (item.Dia_semana ?? item.diaSemana) &&
            String(tarifa.Hora_Inicio ?? tarifa.horaInicio).slice(0, 5) ===
                String(item.Hora_Inicio ?? item.horaInicio).slice(0, 5) &&
            String(tarifa.HoraFim ?? tarifa.horaFim).slice(0, 5) ===
                String(item.HoraFim ?? item.horaFim).slice(0, 5)
        )
    }

    function editarDisponibilidade(item) {
        const tarifa = buscarTarifa(item)

        setEditandoId(item.id)
        setTarifaEditandoId(tarifa?.id ?? null)
        setDiaSemana(item.Dia_semana ?? item.diaSemana)
        setHoraInicio(String(item.Hora_Inicio ?? item.horaInicio).slice(0, 5))
        setHoraFim(String(item.HoraFim ?? item.horaFim).slice(0, 5))
        setPreco(
            tarifa
                ? String(tarifa.Valor ?? tarifa.valor ?? '')
                : ''
        )
        setErro('')

        window.scrollTo({
            top: 0,
            behavior: 'smooth'
        })
    }

    async function enviarRequisicao(endpoint, metodo, token, dados = null) {
        const resposta = await fetch(`${url}${endpoint}`, {
            method: metodo,
            headers: cabecalho(token, dados !== null),
            ...(dados !== null ? { body: JSON.stringify(dados) } : {})
        })

        if (!resposta.ok) {
            const mensagem = await resposta.text()
            throw new Error(mensagem || `Erro ${resposta.status} na operação.`)
        }

        return resposta
    }

    async function salvarDisponibilidade(event) {
        event.preventDefault()

        if (horaFim <= horaInicio) {
            setErro('O horário final deve ser posterior ao horário inicial.')
            return
        }

        if (preco === '' || !Number.isFinite(Number(preco)) || Number(preco) <= 0) {
            setErro('Informe um preço válido para este horário.')
            return
        }

        try {
            setSalvando(true)
            setErro('')

            const token = localStorage.getItem('token')
            const usuarioId = obterUsuarioId(token)

            const dadosDisponibilidade = {
                Dia_semana: diaSemana,
                Hora_Inicio: horaInicio,
                HoraFim: horaFim,
                disponivel: true,
                quadra: { id: quadra.id }
            }

            const dadosTarifa = {
                diaSemana,
                Hora_Inicio: horaInicio,
                HoraFim: horaFim,
                Valor: Number(preco),
                quadra: { id: quadra.id }
            }

            const editando = editandoId !== null

            await enviarRequisicao(
                editando
                    ? `/disponibilidades/${editandoId}`
                    : '/disponibilidades',
                editando ? 'PUT' : 'POST',
                token,
                dadosDisponibilidade
            )

            if (tarifaEditandoId !== null) {
                await enviarRequisicao(
                    `/tarifas/${tarifaEditandoId}/usuario/${usuarioId}`,
                    'PUT',
                    token,
                    dadosTarifa
                )
            } else {
                await enviarRequisicao(
                    `/tarifas/usuario/${usuarioId}`,
                    'POST',
                    token,
                    dadosTarifa
                )
            }

            limparFormulario()
            await carregarDisponibilidades()

            alert(
                editando
                    ? 'Horário e preço atualizados com sucesso!'
                    : 'Horário e preço cadastrados com sucesso!'
            )

        } catch (error) {
            setErro(error.message)
            await carregarDisponibilidades()
        } finally {
            setSalvando(false)
        }
    }

    async function excluirDisponibilidade(id) {
        const item = disponibilidades.find(disponibilidade => disponibilidade.id === id)
        const tarifa = item ? buscarTarifa(item) : null

        const confirmar = window.confirm(
            'Deseja realmente excluir este horário e o preço correspondente?'
        )

        if (!confirmar) return

        try {
            setErro('')

            const token = localStorage.getItem('token')
            const usuarioId = obterUsuarioId(token)

            await enviarRequisicao(
                `/disponibilidades/${id}`,
                'DELETE',
                token
            )

            if (tarifa) {
                await enviarRequisicao(
                    `/tarifas/${tarifa.id}/usuario/${usuarioId}`,
                    'DELETE',
                    token
                )
            }

            if (editandoId === id) {
                limparFormulario()
            }

            await carregarDisponibilidades()
            alert('Horário e preço excluídos com sucesso!')

        } catch (error) {
            setErro(error.message)
            await carregarDisponibilidades()
        }
    }

    function nomeDia(valor) {
        return diasSemana.find(dia => dia.valor === valor)?.nome || valor
    }

    function formatarPreco(item) {
        const tarifa = buscarTarifa(item)
        const valor = tarifa?.Valor ?? tarifa?.valor

        if (valor === undefined || valor === null || valor === '') {
            return 'Preço não informado'
        }

        return Number(valor).toLocaleString('pt-BR', {
            style: 'currency',
            currency: 'BRL'
        })
    }

    return (
        <div className="pagina-disponibilidade">

            <div className="cabecalho-disponibilidade">
                <div>
                    <h2>Gerenciar quadra</h2>
                    <p>{quadra.descricao}</p>
                </div>

                <button type="button" onClick={voltar}>
                    Voltar para quadras
                </button>
            </div>

            <form
                className="formulario-disponibilidade"
                onSubmit={salvarDisponibilidade}
            >
                <h3>
                    {editandoId !== null
                        ? 'Editar horário e preço'
                        : 'Cadastrar horário e preço'}
                </h3>

                <label>Dia da semana</label>

                <select
                    value={diaSemana}
                    onChange={e => setDiaSemana(e.target.value)}
                    required
                >
                    {diasSemana.map(dia => (
                        <option key={dia.valor} value={dia.valor}>
                            {dia.nome}
                        </option>
                    ))}
                </select>

                <div className="horarios-disponibilidade">
                    <div>
                        <label>Horário inicial</label>
                        <input
                            type="time"
                            value={horaInicio}
                            onChange={e => setHoraInicio(e.target.value)}
                            required
                        />
                    </div>

                    <div>
                        <label>Horário final</label>
                        <input
                            type="time"
                            value={horaFim}
                            onChange={e => setHoraFim(e.target.value)}
                            required
                        />
                    </div>
                </div>

                <label htmlFor="preco-disponibilidade">Preço do horário (R$)</label>
                <input
                    id="preco-disponibilidade"
                    type="number"
                    min="0.01"
                    step="0.01"
                    placeholder="Ex.: 80,00"
                    value={preco}
                    onChange={e => setPreco(e.target.value)}
                    required
                />

                {erro && (
                    <p className="erro-disponibilidade">{erro}</p>
                )}

                <button type="submit" disabled={salvando}>
                    {salvando
                        ? 'Salvando...'
                        : editandoId !== null
                            ? 'Salvar alterações'
                            : 'Salvar horário e preço'}
                </button>

                {editandoId !== null && (
                    <button
                        type="button"
                        onClick={limparFormulario}
                    >
                        Cancelar edição
                    </button>
                )}
            </form>

            <div className="lista-disponibilidade">
                <h3>Horários e preços cadastrados</h3>

                {carregando ? (
                    <p>Carregando horários...</p>
                ) : disponibilidades.length === 0 ? (
                    <p>Nenhum horário cadastrado para esta quadra.</p>
                ) : (
                    <div className="tabela-disponibilidade">
                        {disponibilidades.map(item => (
                            <div
                                className="item-disponibilidade"
                                key={item.id}
                            >
                                <div>
                                    <strong>{nomeDia(item.Dia_semana ?? item.diaSemana)}</strong>

                                    <span>
                                        {String(item.Hora_Inicio ?? item.horaInicio).slice(0, 5)}
                                        {' às '}
                                        {String(item.HoraFim ?? item.horaFim).slice(0, 5)}
                                    </span>

                                    <span>{formatarPreco(item)}</span>
                                </div>

                                <div className="acoes-disponibilidade">
                                    <button
                                        type="button"
                                        onClick={() => editarDisponibilidade(item)}
                                    >
                                        Editar
                                    </button>

                                    <button
                                        type="button"
                                        onClick={() => excluirDisponibilidade(item.id)}
                                    >
                                        Excluir
                                    </button>
                                </div>
                            </div>
                        ))}
                    </div>
                )}
            </div>

        </div>
    )
}

export default Disponibilidade
