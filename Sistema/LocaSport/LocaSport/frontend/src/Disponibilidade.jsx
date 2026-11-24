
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

function Disponibilidade({ quadra, voltar }) {
    const [disponibilidades, setDisponibilidades] = useState([])

    const [diaSemana, setDiaSemana] = useState('SEGUNDA_FEIRA')
    const [horaInicio, setHoraInicio] = useState('08:00')
    const [horaFim, setHoraFim] = useState('22:00')

    const [editandoId, setEditandoId] = useState(null)

    const [carregando, setCarregando] = useState(false)
    const [salvando, setSalvando] = useState(false)
    const [erro, setErro] = useState('')

    async function carregarDisponibilidades() {
        try {
            setCarregando(true)
            setErro('')

            const token = localStorage.getItem('token')

            const resposta = await fetch(`${url}/disponiveis`, {
                headers: {
                    Authorization: `Bearer ${token}`
                }
            })

            if (!resposta.ok) {
                throw new Error(`Erro ${resposta.status} ao carregar horários.`)
            }

            const dados = await resposta.json()

            const horariosDaQuadra = dados.filter(
                item => Number(item.quadra?.id) === Number(quadra.id)
            )

            setDisponibilidades(horariosDaQuadra)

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
        setEditandoId(null)
        setErro('')
    }

    function editarDisponibilidade(item) {
        setEditandoId(item.id)
        setDiaSemana(item.Dia_semana)
        setHoraInicio(String(item.Hora_Inicio).slice(0, 5))
        setHoraFim(String(item.HoraFim).slice(0, 5))
        setErro('')

        window.scrollTo({
            top: 0,
            behavior: 'smooth'
        })
    }

    async function salvarDisponibilidade(event) {
        event.preventDefault()

        if (horaFim <= horaInicio) {
            setErro('O horário final deve ser posterior ao horário inicial.')
            return
        }

        try {
            setSalvando(true)
            setErro('')

            const token = localStorage.getItem('token')

            const dados = {
                Dia_semana: diaSemana,
                Hora_Inicio: horaInicio,
                HoraFim: horaFim,
                disponivel: true,
                quadra: {
                    id: quadra.id
                }
            }

            const editando = editandoId !== null

            const resposta = await fetch(
                editando
                    ? `${url}/disponibilidades/${editandoId}`
                    : `${url}/disponibilidades`,
                {
                    method: editando ? 'PUT' : 'POST',
                    headers: {
                        'Content-Type': 'application/json',
                        Authorization: `Bearer ${token}`
                    },
                    body: JSON.stringify(dados)
                }
            )

            if (!resposta.ok) {
                const mensagem = await resposta.text()
                throw new Error(
                    mensagem || 'Não foi possível salvar o horário.'
                )
            }

            limparFormulario()
            await carregarDisponibilidades()

            alert(
                editando
                    ? 'Horário atualizado com sucesso!'
                    : 'Horário cadastrado com sucesso!'
            )

        } catch (error) {
            setErro(error.message)
        } finally {
            setSalvando(false)
        }
    }

    async function excluirDisponibilidade(id) {
        const confirmar = window.confirm(
            'Deseja realmente excluir este horário?'
        )

        if (!confirmar) return

        try {
            setErro('')

            const token = localStorage.getItem('token')

            const resposta = await fetch(
                `${url}/disponibilidades/${id}`,
                {
                    method: 'DELETE',
                    headers: {
                        Authorization: `Bearer ${token}`
                    }
                }
            )

            if (!resposta.ok) {
                const mensagem = await resposta.text()
                throw new Error(
                    mensagem || 'Não foi possível excluir o horário.'
                )
            }

            if (editandoId === id) {
                limparFormulario()
            }

            await carregarDisponibilidades()

            alert('Horário excluído com sucesso!')

        } catch (error) {
            setErro(error.message)
        }
    }

    function nomeDia(valor) {
        return diasSemana.find(dia => dia.valor === valor)?.nome || valor
    }

    return (
        <div className="pagina-disponibilidade">

            <div className="cabecalho-disponibilidade">
                <div>
                    <h2>Disponibilidade da quadra</h2>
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
                        ? 'Editar horário'
                        : 'Cadastrar horário'}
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

                {erro && (
                    <p className="erro-disponibilidade">{erro}</p>
                )}

                <button type="submit" disabled={salvando}>
                    {salvando
                        ? 'Salvando...'
                        : editandoId !== null
                            ? 'Salvar alterações'
                            : 'Salvar horário'}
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
                <h3>Horários cadastrados</h3>

                {carregando ? (
                    <p>Carregando horários...</p>
                ) : disponibilidades.length === 0 ? (
                    <p>Nenhum horário disponível cadastrado para esta quadra.</p>
                ) : (
                    <div className="tabela-disponibilidade">
                        {disponibilidades.map(item => (
                            <div
                                className="item-disponibilidade"
                                key={item.id}
                            >
                                <div>
                                    <strong>{nomeDia(item.Dia_semana)}</strong>

                                    <span>
                                        {String(item.Hora_Inicio).slice(0, 5)}
                                        {' às '}
                                        {String(item.HoraFim).slice(0, 5)}
                                    </span>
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
