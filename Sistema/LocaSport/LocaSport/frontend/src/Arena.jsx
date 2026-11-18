
import { useState, useEffect } from "react";
import './Arena.css'

function Arena() {
    const [nome, setNome] = useState('')
    const [cnpj, setCnpj] = useState('')
    const [endereco, setEndereco] = useState('')
    const [telefone, setTelefone] = useState('')
    const [descricao, setDescricao] = useState('')
    const [percentualTaxaReserva, setPercentualTaxaReserva] = useState('0')
    const [statusId, setStatusId] = useState('')
    const [statusDisponiveis, setStatusDisponiveis] = useState([])
    const [erro, setErro] = useState('')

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

            const resposta = await fetch(
                'https://locasport-api-b8c2gagrd8hqhmc9.southafricanorth-01.azurewebsites.net/arenas',
                {
                    method: 'POST',
                    headers: {
                        'Content-Type': 'application/json',
                        Authorization: `Bearer ${token}`
                    },
                    body: JSON.stringify(arena)
                }
            )

            if (!resposta.ok) {
                throw new Error('Não foi possível cadastrar a arena.')
            }

            await resposta.json()

            alert('Arena cadastrada com sucesso!')

        } catch (erro) {
            setErro(erro.message)
        }
    }

    async function carregarStatus() {
        try {
            const token = localStorage.getItem('token')

            const resposta = await fetch(
                'https://locasport-api-b8c2gagrd8hqhmc9.southafricanorth-01.azurewebsites.net/arena-status',
                {
                    headers: {
                        Authorization: `Bearer ${token}`
                    }
                }
            )

            if (!resposta.ok) {
                throw new Error('Não foi possível carregar os status.')
            }

            const dados = await resposta.json()

            setStatusDisponiveis(dados)

        } catch (erro) {
            setErro(erro.message)
        }
    }

    useEffect(() => {
        carregarStatus()
    }, [])

    return (
        <div className="pagina-arena">
            <h1>Cadastro de Arena</h1>
            <p>Cadastre e configure sua arena esportiva.</p>

            {erro && <p>{erro}</p>}

            <form onSubmit={cadastrarArena}>
                <label>Nome da arena</label>
                <input
                    value={nome}
                    onChange={(e) => setNome(e.target.value)}
                    placeholder="Ex: Arena Esportiva"
                />

                <label>CNPJ</label>
                <input
                    value={cnpj}
                    onChange={(e) => setCnpj(e.target.value)}
                    placeholder="Digite o CNPJ"
                />

                <label>Endereço</label>
                <input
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

                <button type="submit">Cadastrar Arena</button>
            </form>
        </div>
    )
}

export default Arena
