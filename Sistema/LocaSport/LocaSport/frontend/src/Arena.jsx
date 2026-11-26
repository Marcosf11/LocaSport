
import { useState, useEffect, useRef } from 'react'
import {
    MapContainer,
    TileLayer,
    Marker
} from 'react-leaflet'
import L from 'leaflet'

import 'leaflet/dist/leaflet.css'
import './Arena.css'
import Quadra from './Quadra'

import markerIcon from 'leaflet/dist/images/marker-icon.png'
import markerShadow from 'leaflet/dist/images/marker-shadow.png'

const iconeMarcador = L.icon({
    iconUrl: markerIcon,
    shadowUrl: markerShadow,
    iconSize: [25, 41],
    iconAnchor: [12, 41],
    popupAnchor: [1, -34],
    shadowSize: [41, 41]
})

function Arena({ acaoInicial }) {
    const [tela, setTela] = useState('lista')
    const [arenaSelecionada, setArenaSelecionada] = useState(null)

    const [arenas, setArenas] = useState([])
    const [statusDisponiveis, setStatusDisponiveis] = useState([])

    const [nome, setNome] = useState('')
    const [cnpj, setCnpj] = useState('')
    const [cep, setCep] = useState('')
    const [logradouro, setLogradouro] = useState('')
    const [bairro, setBairro] = useState('')
    const [cidade, setCidade] = useState('')
    const [uf, setUf] = useState('')
    const [numero, setNumero] = useState('')
    const [complemento, setComplemento] = useState('')
    const [telefone, setTelefone] = useState('')
    const [descricao, setDescricao] = useState('')
    const [percentualTaxaReserva, setPercentualTaxaReserva] = useState('0')
    const [statusId, setStatusId] = useState('')

    const [cepConsultado, setCepConsultado] = useState(false)
    const [buscandoCep, setBuscandoCep] = useState(false)
    const [erroCep, setErroCep] = useState('')

    const [latitude, setLatitude] = useState(null)
    const [longitude, setLongitude] = useState(null)
    const [mapaVisivel, setMapaVisivel] = useState(false)
    const [chaveMapa, setChaveMapa] = useState(0)
    const [localizandoEndereco, setLocalizandoEndereco] = useState(false)
    const [erroLocalizacao, setErroLocalizacao] = useState('')

    const [erro, setErro] = useState('')
    const [erroQuadras, setErroQuadras] = useState('')
    const [carregando, setCarregando] = useState(true)
    const [carregandoQuadras, setCarregandoQuadras] = useState(false)

    const ultimaBuscaRef = useRef(0)

    const url = 'https://locasport-api-b8c2gagrd8hqhmc9.southafricanorth-01.azurewebsites.net'

    // FORMATAR CEP

    function formatarCep(valor) {
        const numeros = valor.replace(/\D/g, '').slice(0, 8)

        if (numeros.length > 5) {
            return `${numeros.slice(0, 5)}-${numeros.slice(5)}`
        }

        return numeros
    }

    // LIMPAR DADOS DE LOCALIZAÇÃO

    function limparLocalizacao() {
        setLatitude(null)
        setLongitude(null)
        setMapaVisivel(false)
        setErroLocalizacao('')
    }

    // ALTERAR CEP

    function alterarCep(valor) {
        setCep(formatarCep(valor))
        setLogradouro('')
        setBairro('')
        setCidade('')
        setUf('')
        setNumero('')
        setComplemento('')
        setCepConsultado(false)
        setErroCep('')
        limparLocalizacao()
    }

    // BUSCAR CEP NO VIACEP

    async function buscarCep() {
        setErroCep('')
        setCepConsultado(false)

        const cepLimpo = cep.replace(/\D/g, '')

        if (cepLimpo.length !== 8) {
            setErroCep('Informe um CEP válido com 8 números.')
            return
        }

        try {
            setBuscandoCep(true)

            const resposta = await fetch(
                `https://viacep.com.br/ws/${cepLimpo}/json/`
            )

            if (!resposta.ok) {
                throw new Error('Não foi possível consultar o CEP.')
            }

            const dados = await resposta.json()

            if (dados.erro) {
                throw new Error('CEP não encontrado. Verifique os números informados.')
            }

            setLogradouro(dados.logradouro || '')
            setBairro(dados.bairro || '')
            setCidade(dados.localidade || '')
            setUf(dados.uf || '')
            setCepConsultado(true)

            limparLocalizacao()

        } catch (erro) {
            setErroCep(erro.message)
        } finally {
            setBuscandoCep(false)
        }
    }

    // MONTAR ENDEREÇO COMPLETO PARA SALVAR

    function montarEnderecoCompleto() {
        const partes = []

        if (logradouro.trim()) {
            partes.push(logradouro.trim())
        }

        if (numero.trim()) {
            partes.push(`nº ${numero.trim()}`)
        }

        if (complemento.trim()) {
            partes.push(complemento.trim())
        }

        if (bairro.trim()) {
            partes.push(bairro.trim())
        }

        const cidadeEstado = [cidade.trim(), uf.trim()]
            .filter(Boolean)
            .join(' - ')

        if (cidadeEstado) {
            partes.push(cidadeEstado)
        }

        if (cep.trim()) {
            partes.push(`CEP ${cep.trim()}`)
        }

        partes.push('Brasil')

        return partes.join(', ')
    }

    // MONTAR ENDEREÇO SOMENTE PARA LOCALIZAÇÃO
    // NÃO INCLUI NÚMERO, COMPLEMENTO OU CEP

    function montarEnderecoParaLocalizacao() {
        return [
            logradouro.trim(),
            bairro.trim(),
            cidade.trim(),
            uf.trim(),
            'Brasil'
        ]
            .filter(Boolean)
            .join(', ')
    }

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

            await resposta.json()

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

    // LOCALIZAR ENDEREÇO NO OPENSTREETMAP

    async function localizarEndereco() {
        setErroLocalizacao('')

        if (!cepConsultado) {
            setErroLocalizacao('Consulte o CEP antes de localizar a arena.')
            return
        }

        if (!logradouro.trim() || !cidade.trim() || !uf.trim()) {
            setErroLocalizacao(
                'Confira se o logradouro, a cidade e o estado foram preenchidos.'
            )
            return
        }

        const enderecoParaBusca = montarEnderecoParaLocalizacao()

        const agora = Date.now()
        const intervalo = agora - ultimaBuscaRef.current

        if (intervalo < 1100) {
            setErroLocalizacao('Aguarde um instante antes de realizar outra busca.')
            return
        }

        try {
            setLocalizandoEndereco(true)
            ultimaBuscaRef.current = Date.now()

            const parametros = new URLSearchParams({
                format: 'jsonv2',
                limit: '1',
                countrycodes: 'br',
                'accept-language': 'pt-BR',
                q: enderecoParaBusca
            })

            const resposta = await fetch(
                `https://nominatim.openstreetmap.org/search?${parametros.toString()}`,
                {
                    headers: {
                        'Accept-Language': 'pt-BR'
                    }
                }
            )

            if (!resposta.ok) {
                throw new Error('Não foi possível consultar o serviço de localização.')
            }

            const resultados = await resposta.json()

            if (!resultados || resultados.length === 0) {
                throw new Error(
                    'Rua não encontrada no mapa. Confira o logradouro, bairro e cidade.'
                )
            }

            const resultado = resultados[0]
            const novaLatitude = Number(resultado.lat)
            const novaLongitude = Number(resultado.lon)

            if (
                !Number.isFinite(novaLatitude) ||
                !Number.isFinite(novaLongitude)
            ) {
                throw new Error('O serviço retornou coordenadas inválidas.')
            }

            setLatitude(novaLatitude)
            setLongitude(novaLongitude)
            setMapaVisivel(true)
            setChaveMapa((valor) => valor + 1)

        } catch (erro) {
            setErroLocalizacao(erro.message)
        } finally {
            setLocalizandoEndereco(false)
        }
    }

    // ALTERAR POSIÇÃO DO MARCADOR

    function atualizarPosicaoMarcador(evento) {
        const posicao = evento.target.getLatLng()

        setLatitude(posicao.lat)
        setLongitude(posicao.lng)
    }

    // CADASTRAR ARENA

    async function cadastrarArena(e) {
        e.preventDefault()
        setErro('')

        if (!cepConsultado) {
            setErro('Consulte o CEP antes de cadastrar a arena.')
            return
        }

        if (!numero.trim()) {
            setErro('Informe o número do endereço.')
            return
        }

        if (latitude === null || longitude === null) {
            setErro('Localize o endereço e confirme a posição da arena no mapa antes de cadastrar.')
            return
        }

        try {
            const token = localStorage.getItem('token')

            const arena = {
                nome,
                cnpj,
                endereco: montarEnderecoCompleto(),
                telefone,
                descricao,
                latitude,
                longitude,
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
            setCep('')
            setLogradouro('')
            setBairro('')
            setCidade('')
            setUf('')
            setNumero('')
            setComplemento('')
            setTelefone('')
            setDescricao('')
            setPercentualTaxaReserva('0')
            setStatusId('')
            setCepConsultado(false)

            limparLocalizacao()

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

                    {erro && <p className="erro-arena">{erro}</p>}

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
                                        Taxa de reserva:{' '}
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

                    {erro && <p className="erro-arena">{erro}</p>}

                    <form onSubmit={cadastrarArena}>
                        <label htmlFor="nome-arena">Nome da arena</label>
                        <input
                            id="nome-arena"
                            required
                            value={nome}
                            onChange={(e) => setNome(e.target.value)}
                            placeholder="Ex: Arena Esportiva"
                        />

                        <label htmlFor="cnpj-arena">CNPJ</label>
                        <input
                            id="cnpj-arena"
                            required
                            value={cnpj}
                            onChange={(e) => setCnpj(e.target.value)}
                            placeholder="Digite o CNPJ"
                        />

                        <label htmlFor="cep-arena" className="campo-cep-label">
                            CEP
                        </label>

                        <div className="campo-cep">
                            <input
                                id="cep-arena"
                                required
                                inputMode="numeric"
                                value={cep}
                                onChange={(e) => alterarCep(e.target.value)}
                                placeholder="00000-000"
                                maxLength={9}
                            />

                            <button
                                type="button"
                                onClick={buscarCep}
                                disabled={buscandoCep || cep.replace(/\D/g, '').length !== 8}
                                className="botao-buscar-cep"
                            >
                                {buscandoCep ? 'Consultando...' : 'Buscar CEP'}
                            </button>
                        </div>

                        {erroCep && (
                            <p className="erro-cep">{erroCep}</p>
                        )}

                        {cepConsultado && (
                            <>
                                <label htmlFor="logradouro-arena">
                                    Rua / Logradouro
                                </label>
                                <input
                                    id="logradouro-arena"
                                    value={logradouro}
                                    onChange={(e) => {
                                        setLogradouro(e.target.value)
                                        limparLocalizacao()
                                    }}
                                    placeholder="Rua ou avenida"
                                />

                                <label htmlFor="numero-arena">Número</label>
                                <input
                                    id="numero-arena"
                                    required
                                    value={numero}
                                    onChange={(e) => {
                                        setNumero(e.target.value)
                                        limparLocalizacao()
                                    }}
                                    placeholder="Número do imóvel"
                                />

                                <label htmlFor="complemento-arena">
                                    Complemento (opcional)
                                </label>
                                <input
                                    id="complemento-arena"
                                    value={complemento}
                                    onChange={(e) => {
                                        setComplemento(e.target.value)
                                        limparLocalizacao()
                                    }}
                                    placeholder="Bloco, sala, referência..."
                                />

                                <label htmlFor="bairro-arena">Bairro</label>
                                <input
                                    id="bairro-arena"
                                    value={bairro}
                                    onChange={(e) => {
                                        setBairro(e.target.value)
                                        limparLocalizacao()
                                    }}
                                    placeholder="Bairro"
                                />

                                <label htmlFor="cidade-arena">Cidade</label>
                                <input
                                    id="cidade-arena"
                                    value={cidade}
                                    onChange={(e) => {
                                        setCidade(e.target.value)
                                        limparLocalizacao()
                                    }}
                                    placeholder="Cidade"
                                />

                                <label htmlFor="uf-arena">Estado</label>
                                <input
                                    id="uf-arena"
                                    value={uf}
                                    onChange={(e) => {
                                        setUf(e.target.value)
                                        limparLocalizacao()
                                    }}
                                    placeholder="UF"
                                    maxLength={2}
                                />

                                <div className="resumo-endereco">
                                    <strong>Endereço completo:</strong>
                                    <p>{montarEnderecoCompleto()}</p>
                                </div>

                                <div className="localizar-endereco">
                                    <button
                                        type="button"
                                        onClick={localizarEndereco}
                                        disabled={localizandoEndereco}
                                        className="botao-localizar"
                                    >
                                        {localizandoEndereco
                                            ? 'Localizando...'
                                            : 'Localizar arena no mapa'}
                                    </button>
                                </div>

                                {erroLocalizacao && (
                                    <p className="erro-localizacao">
                                        {erroLocalizacao}
                                    </p>
                                )}

                                {mapaVisivel && latitude !== null && longitude !== null && (
                                    <div className="localizacao-arena">
                                        <p className="instrucao-mapa">
                                            Confira a localização. Se necessário, arraste
                                            o marcador até a posição correta da arena.
                                        </p>

                                        <MapContainer
                                            key={chaveMapa}
                                            center={[latitude, longitude]}
                                            zoom={17}
                                            scrollWheelZoom
                                            className="mapa-arena"
                                        >
                                            <TileLayer
                                                attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
                                                url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
                                            />

                                            <Marker
                                                position={[latitude, longitude]}
                                                icon={iconeMarcador}
                                                draggable
                                                eventHandlers={{
                                                    dragend: atualizarPosicaoMarcador
                                                }}
                                            />
                                        </MapContainer>

                                        <div className="coordenadas-arena">
                                            <span>
                                                Latitude: {latitude.toFixed(7)}
                                            </span>
                                            <span>
                                                Longitude: {longitude.toFixed(7)}
                                            </span>
                                        </div>
                                    </div>
                                )}
                            </>
                        )}

                        <label htmlFor="telefone-arena">Telefone</label>
                        <input
                            id="telefone-arena"
                            value={telefone}
                            onChange={(e) => setTelefone(e.target.value)}
                            placeholder="Telefone de contato"
                        />

                        <label htmlFor="descricao-arena" className="campo-descricao-label">
                            Descrição
                        </label>
                        <textarea
                            id="descricao-arena"
                            value={descricao}
                            onChange={(e) => setDescricao(e.target.value)}
                            placeholder="Conte um pouco sobre sua arena"
                        />

                        <label htmlFor="taxa-arena">Taxa de reserva (%)</label>
                        <input
                            id="taxa-arena"
                            type="number"
                            min="0"
                            max="100"
                            step="0.01"
                            value={percentualTaxaReserva}
                            onChange={(e) => setPercentualTaxaReserva(e.target.value)}
                        />

                        <label htmlFor="status-arena">Status</label>
                        <select
                            id="status-arena"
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
