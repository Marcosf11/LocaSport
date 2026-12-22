import { solicitarBloqueio } from './bloqueioApi'
import { requisicaoApi } from './auth'
import { Aviso, Botao, Confirmacao, Dialogo, Estados } from './GestaoUI'

import { useCallback, useEffect, useState } from 'react'
import './Disponibilidade.css'

const url = '/backend'

function BloqueioQuadra({ quadra, voltar, embutido }) {

    const [bloqueios, setBloqueios] = useState([])
    const [data, setData] = useState('')
    const [horaInicio, setHoraInicio] = useState('08:00')
    const [horaFim, setHoraFim] = useState('22:00')
    const [motivo, setMotivo] = useState('')

    const [carregando, setCarregando] = useState(false)
    const [salvando, setSalvando] = useState(false)
    const [erro, setErro] = useState('')
    const [sucesso, setSucesso] = useState('')
    const [impacto, setImpacto] = useState(null)
    const [confirmacao, setConfirmacao] = useState(null)

    const carregarBloqueios = useCallback(async () => {
        try {
            setCarregando(true)
            setErro('')


            const resposta = await requisicaoApi(
                `${url}/bloqueios/quadra/${quadra.id}`,
                {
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
    }, [quadra.id])

    useEffect(() => {
        let ativo = true
        Promise.resolve().then(() => { if (ativo) carregarBloqueios() })
        return () => { ativo = false }
    }, [carregarBloqueios])

    async function salvarBloqueio(event) {
        event.preventDefault()
        setSucesso('')
        if (horaFim <= horaInicio) {
            setErro('O horário final deve ser posterior ao inicial.')
            return
        }
        if (!motivo.trim()) {
            setErro('Informe o motivo do bloqueio.')
            return
        }

        await enviarBloqueio({ data, horaInicio, horaFim, motivo: motivo.trim(), quadra: { id: quadra.id } })
    }

    async function enviarBloqueio(pedido, reservas) {
        if (salvando || pedido.quadra.id !== quadra.id) return
        setSalvando(true)
        setErro('')
        setImpacto(null)
        try {
            const resultado = await solicitarBloqueio(requisicaoApi, pedido, reservas)
            if (resultado.impacto) return setImpacto(resultado.impacto)
            if (resultado.erro) return setErro(resultado.erro)
            setData('')
            setHoraInicio('08:00')
            setHoraFim('22:00')
            setMotivo('')

            await carregarBloqueios()

            setSucesso(resultado.sucesso)
        } catch {
            setErro('Não foi possível confirmar o resultado. Atualize a agenda antes de tentar novamente.')
        } finally {
            setSalvando(false)
        }
    }

    async function excluirBloqueio(id) {
        if (salvando) return
        setSalvando(true)
        setSucesso('')

        try {
            setErro('')


            const resposta = await requisicaoApi(`${url}/bloqueios/${id}`, {
                method: 'DELETE',
            })

            if (!resposta.ok) {
                setErro('Não foi possível excluir o bloqueio. Atualize a agenda e tente novamente.')
                return
            }

            await carregarBloqueios()

            setSucesso('Bloqueio excluído com sucesso!')

        } catch (error) {
            setErro(error.message)
        } finally {
            setSalvando(false)
        }
    }

    return (
        <div className="pagina-disponibilidade">
            {!embutido && <header className="cabecalho-disponibilidade">
                <div>
                    <h2>Bloqueios da quadra</h2>
                    <p>{[quadra.arena?.nome, quadra.descricao].filter(Boolean).join(' · ')}</p>
                </div>
                <button className="disponibilidade-secundario" type="button" onClick={voltar}>‹ Voltar para quadras</button>
            </header>}
            <Aviso>{sucesso}</Aviso>
            {impacto && impacto.pedido.quadra.id === quadra.id && (
                <Dialogo titulo="Cancelar reservas e bloquear horário?" cancelar={() => setImpacto(null)}>
                    {impacto.mudou && <p role="alert">A agenda mudou. Confira a nova lista antes de confirmar.</p>}
                    <p><strong>{quadra.descricao}</strong> · {impacto.pedido.data.split('-').reverse().join('/')}
                        {' '}das {impacto.pedido.horaInicio} às {impacto.pedido.horaFim}</p>
                    <p>Motivo enviado aos clientes: {impacto.pedido.motivo}</p>
                    <p>Reservas que serão canceladas integralmente ({impacto.reservas.length})</p>
                    <ul>
                        {impacto.reservas.map(r => (
                            <li key={r.id}>#{r.id} · {r.inicio.slice(0, 5)} às {r.fim.slice(0, 5)} · {r.status}</li>
                        ))}
                    </ul>
                    <p>Os clientes serão notificados. Estornos aplicáveis seguirão o fluxo de interdição.
                        Remover o bloqueio depois não restaura as reservas.</p>
                    <div className="gestao-acoes">
                        <Botao variante="secundario" autoFocus onClick={() => setImpacto(null)}>Voltar</Botao>
                        <Botao variante="perigo" disabled={salvando}
                            onClick={() => enviarBloqueio(impacto.pedido, impacto.reservas)}>
                            Cancelar reservas e bloquear
                        </Botao>
                    </div>
                </Dialogo>
            )}
            {confirmacao != null && <Confirmacao titulo="Excluir bloqueio?" mensagem="Deseja remover este bloqueio da agenda da quadra?" rotulo="Excluir bloqueio"
                cancelar={() => setConfirmacao(null)} confirmar={() => {
                    const alvo = confirmacao
                    setConfirmacao(null)
                    excluirBloqueio(alvo)
                }} />}

            <div className="paineis-disponibilidade">
                <form className="formulario-disponibilidade" onSubmit={salvarBloqueio}>
                    <h3>Novo bloqueio</h3>
                    <p>Se houver reservas no período, você poderá revisá-las antes de confirmar o cancelamento.</p>
                    <label className="campo-disponibilidade">
                        Data
                        <input type="date" value={data} onChange={e => setData(e.target.value)}
                            min={new Date().toLocaleDateString('sv-SE', { timeZone: 'America/Sao_Paulo' })} required />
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
                    {carregando ? <Estados carregando /> : bloqueios.length === 0 ? (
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
                                        disabled={salvando} onClick={() => setConfirmacao(bloqueio.id)}>Excluir</button>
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
