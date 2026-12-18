import { requisicaoApi, requisicaoConta } from './auth'
import { consultarQuadrasArena } from './quadrasArena'
import { Aviso, Botao, Campo, Estados, Paginacao, Status } from './GestaoUI'
import { consultarCep } from './viaCep'

import { useCallback, useMemo, useState, useEffect, useRef } from 'react'
import {
    MapContainer,
    TileLayer,
    Marker
} from 'react-leaflet'
import L from 'leaflet'

import 'leaflet/dist/leaflet.css'
import './Arena.css'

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

const url = '/backend'

function Arena({ abrirQuadras, cadastroInicial = false, global = false }) {
    const [erro, setErro] = useState('')
    const [administradores, setAdministradores] = useState([])
    const [responsavel, setResponsavel] = useState('')
    const [tela, setTela] = useState(cadastroInicial ? 'cadastro' : 'lista')
    const [busca, setBusca] = useState('')
    const [localFiltro, setLocalFiltro] = useState('')
    const [statusFiltro, setStatusFiltro] = useState('')
    const [pagina, setPagina] = useState(1)
    const [sucesso, setSucesso] = useState('')
    const [salvando, setSalvando] = useState(false)
    const envio = useRef(false)
    const [arenaSelecionada, setArenaSelecionada] = useState(null)

    useEffect(() => {
        if (!global || tela !== 'cadastro') return
        const controle = new AbortController()
        requisicaoConta('/api/superadmin/administradores', { signal: controle.signal })
            .then(lista => setAdministradores(lista.filter(a => a.ativo)))
            .catch(e => { if (!controle.signal.aborted) setErro(e.message) })
        return () => controle.abort()
    }, [global, tela])

    const [arenas, setArenas] = useState([])
    const [contagemQuadras, setContagemQuadras] = useState({})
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

    const [carregando, setCarregando] = useState(true)

    const ultimaBuscaRef = useRef(0)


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
        if (buscandoCep || localizandoEndereco) return
        setErroCep('')

        const cepLimpo = cep.replace(/\D/g, '')

        if (cepLimpo.length !== 8) {
            setErroCep('Informe um CEP válido com 8 números.')
            return
        }

        try {
            setBuscandoCep(true)

            const dados = await consultarCep(cepLimpo)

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

    const carregarArenas = useCallback(async () => {
        try {
            setCarregando(true)

            const resposta = await requisicaoApi(`${url}/arenas`, {
            })

            if (!resposta.ok) {
                throw new Error('Não foi possível carregar suas arenas.')
            }

            const dados = await resposta.json()
            setArenas(dados)


        } catch (erro) {
            setErro(erro.message)
        } finally {
            setCarregando(false)
        }
    }, [])

    // CARREGAR STATUS

    const carregarStatus = useCallback(async () => {
        try {

            const resposta = await requisicaoApi(`${url}/arena-status`, {
            })

            if (!resposta.ok) {
                throw new Error('Não foi possível carregar os status.')
            }

            const dados = await resposta.json()
            setStatusDisponiveis(dados)

        } catch (erro) {
            setErro(erro.message)
        }
    }, [])

    // CARREGAMENTO INICIAL

    useEffect(() => {
        let ativo = true
        Promise.resolve().then(() => {
            if (ativo) {
                carregarArenas()
                carregarStatus()
            }
        })
        return () => { ativo = false }
    }, [carregarArenas, carregarStatus])

    // LOCALIZAR ENDEREÇO NO OPENSTREETMAP

    async function localizarEndereco() {
        if (localizandoEndereco || buscandoCep) return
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
                resultado.lat == null || resultado.lon == null || resultado.lat === '' || resultado.lon === '' ||
                !Number.isFinite(novaLatitude) || Math.abs(novaLatitude) > 90 ||
                !Number.isFinite(novaLongitude) || Math.abs(novaLongitude) > 180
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
        if (envio.current || buscandoCep || localizandoEndereco) return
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

        envio.current = true
        setSalvando(true)
        try {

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

            const destino = url + '/arenas' + (global ? '?administradorId=' + responsavel : '')
            const resposta = await requisicaoApi(destino, {
                method: 'POST',
                headers: {
                    'Content-Type': 'application/json',
                },
                body: JSON.stringify(arena)
            })

            if (!resposta.ok) {
                throw new Error('Não foi possível cadastrar a arena.')
            }

            setResponsavel('')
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

            setSucesso('Arena cadastrada com sucesso.')

        } catch (erro) {
            setErro(erro.message)
        } finally {
            envio.current = false
            setSalvando(false)
        }
    }

    // VISUALIZAR ARENA

    function visualizarArena(arena) {
        setArenaSelecionada(arena)
        setTela('detalhes')
    }

    const normalizar = valor => (valor || '').normalize('NFD').replace(/\p{M}/gu, '').toLowerCase()
    const filtradas = useMemo(() => arenas.filter(arena => normalizar(arena.nome).includes(normalizar(busca.trim())) &&
        normalizar(arena.endereco).includes(normalizar(localFiltro.trim())) &&
        (!statusFiltro || String(arena.status?.id) === statusFiltro)), [arenas, busca, localFiltro, statusFiltro])
    const porPagina = 8
    const paginaAtual = Math.min(pagina, Math.max(1, Math.ceil(filtradas.length / porPagina)))

    const paginaVisivel = useMemo(() => filtradas.slice((paginaAtual - 1) * porPagina, paginaAtual * porPagina),
        [filtradas, paginaAtual, porPagina])

    useEffect(() => {
        if (tela !== 'lista' || !paginaVisivel.length) return
        const consulta = new AbortController()
        Promise.allSettled(paginaVisivel.map(async arena => {
            const quadras = await consultarQuadrasArena(url, arena.id, consulta.signal)
            return [arena.id, quadras.length]
        })).then(resultados => {
            if (!consulta.signal.aborted) {
                setContagemQuadras(Object.fromEntries(resultados
                    .filter(resultado => resultado.status === 'fulfilled').map(resultado => resultado.value)))
            }
        })
        return () => consulta.abort()
    }, [tela, paginaVisivel])

    function editar(arena) {
        setArenaSelecionada(arena)
        setErro('')
        setSucesso('')
        setTela('edicao')
    }

    return <div className="pagina-arena gestao">
        {tela === 'edicao' && <EditarArena arena={arenaSelecionada}
            cancelar={() => visualizarArena(arenaSelecionada)}
            concluir={atualizada => {
                setArenas(lista => lista.map(a => a.id === atualizada.id ? atualizada : a))
                setSucesso('Arena atualizada com sucesso.')
                setTela('lista')
            }} />}
        {tela === 'lista' && <>
            <header className="cabecalho-arena">
                <div><h1>{global ? 'Arenas' : 'Minhas arenas'}</h1><p>Consulte suas unidades e gerencie as quadras vinculadas.</p></div>
                <Botao onClick={() => { setErro(''); setSucesso(''); setTela('cadastro') }}>+ Cadastrar arena</Botao>
            </header>
            <Aviso erro>{erro}</Aviso><Aviso>{sucesso}</Aviso>
            {erro && !carregando && <Botao variante="secundario" onClick={() => { setErro(''); carregarArenas(); carregarStatus() }}>Tentar novamente</Botao>}
            <div className="gestao-filtros">
                <Campo rotulo="Pesquisar arena"><input type="search" value={busca} placeholder="Nome da arena"
                    onChange={e => { setBusca(e.target.value); setPagina(1) }} /></Campo>
                <Campo rotulo="Localização"><input type="search" value={localFiltro} placeholder="Cidade, bairro ou endereço"
                    onChange={e => { setLocalFiltro(e.target.value); setPagina(1) }} /></Campo>
                <Campo rotulo="Status"><select value={statusFiltro} onChange={e => { setStatusFiltro(e.target.value); setPagina(1) }}>
                    <option value="">Todos</option>{statusDisponiveis.map(status => <option key={status.id} value={status.id}>{status.descricao}</option>)}
                </select></Campo>
            </div>
            {!carregando && <p className="gestao-contagem" role="status">{filtradas.length} {filtradas.length === 1 ? 'arena' : 'arenas'}</p>}
            <Estados carregando={carregando} vazio={!filtradas.length && (erro ? 'Não foi possível carregar as arenas.' : 'Nenhuma arena encontrada.')}>
                <div className="lista-arenas">
                    {paginaVisivel.map(arena => (
                        <article className="card-arena" key={arena.id}>
                            <h3>{arena.nome}</h3>
                            <p>{arena.endereco}</p>
                            <Status valor={arena.status?.descricao} />
                            {contagemQuadras[arena.id] != null && <p>{contagemQuadras[arena.id]} {contagemQuadras[arena.id] === 1 ? 'quadra' : 'quadras'}</p>}
                            <div className="gestao-acoes">
                                <Botao variante="secundario" onClick={() => visualizarArena(arena)}>Visualizar</Botao>
                                <Botao variante="secundario" onClick={() => editar(arena)}>Editar arena</Botao>
                                <Botao onClick={() => abrirQuadras(arena.id)}>Ver quadras</Botao>
                            </div>
                        </article>
                    ))}
                </div>
                <Paginacao pagina={paginaAtual} total={filtradas.length} porPagina={porPagina} navegar={setPagina} />
            </Estados>
        </>}
        {tela === 'cadastro' && <>
            <header className="cabecalho-arena">
                <div><h1>Cadastrar arena</h1><p>Registre os dados e confirme a localização da unidade.</p></div>
                <Botao variante="secundario" disabled={salvando || buscandoCep || localizandoEndereco} onClick={() => {
                    setErro(''); setTela('lista')
                }}>‹ Voltar para arenas</Botao>
            </header>
                    <form className="formulario-arena" onSubmit={cadastrarArena}>
                        <fieldset className="gestao-form-grade arena-cadastro-dados" disabled={salvando}>
                            <legend>Dados cadastrais</legend>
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

                        </fieldset>
                        <fieldset className="gestao-form-grade arena-cadastro-local" disabled={salvando || buscandoCep || localizandoEndereco}>
                            <legend>Endereço e localização</legend>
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
                            <p className="erro-cep" role="alert">{erroCep}</p>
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
                                    <p className="erro-localizacao" role="alert">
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
                                                draggable={!localizandoEndereco}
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

                        </fieldset>
                        <fieldset className="gestao-form-grade arena-cadastro-config" disabled={salvando}>
                            <legend>Configurações</legend>
                        {global && <>
                            <label htmlFor="gestor">Administrador responsável</label>
                            <select id="gestor" required value={responsavel} onChange={e => setResponsavel(e.target.value)}>
                                <option value="">Selecione um administrador ativo</option>
                                {administradores.map(a => <option key={a.id} value={a.id}>{a.nome} · {a.email}</option>)}
                            </select>
                        </>}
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

                        </fieldset>
                        <Aviso erro>{erro}</Aviso>
                        <Botao type="submit" disabled={salvando || buscandoCep || localizandoEndereco}>
                            {salvando ? 'Salvando…' : 'Cadastrar arena'}
                        </Botao>
                    </form>
        </>}
        {tela === 'detalhes' && arenaSelecionada && <>
            <header className="cabecalho-arena">
                <div>
                    <h1>{arenaSelecionada.nome}</h1>
                    <Status valor={arenaSelecionada.status?.descricao} />
                </div>
                <div className="gestao-acoes">
                    <Botao variante="secundario" onClick={() => setTela('lista')}>‹ Minhas arenas</Botao>
                    <Botao variante="secundario" onClick={() => editar(arenaSelecionada)}>Editar arena</Botao>
                    <Botao onClick={() => abrirQuadras(arenaSelecionada.id)}>Ver quadras</Botao>
                </div>
            </header>
            <div className="arena-detalhes">
                <section className="gestao-resumo">
                    <h2>Dados cadastrais</h2>
                    <dl>
                        <dt>CNPJ</dt><dd>{arenaSelecionada.cnpj || 'Não informado'}</dd>
                        <dt>Telefone</dt><dd>{arenaSelecionada.telefone || 'Não informado'}</dd>
                        <dt>Descrição</dt><dd>{arenaSelecionada.descricao || 'Não informada'}</dd>
                    </dl>
                </section>
                <section className="gestao-resumo">
                    <h2>Configurações e taxa de reserva</h2>
                    <p>{arenaSelecionada.percentualTaxaReserva == null ? 'Taxa não informada' :
                        arenaSelecionada.percentualTaxaReserva + '% · Taxa padrão das quadras vinculadas'}</p>
                </section>
                <section className="gestao-resumo arena-detalhes-local">
                    <h2>Endereço e localização</h2>
                    <p>{arenaSelecionada.endereco || 'Endereço não informado'}</p>
                    {arenaSelecionada.latitude != null && arenaSelecionada.longitude != null && <MapContainer
                        key={arenaSelecionada.id} center={[arenaSelecionada.latitude, arenaSelecionada.longitude]}
                        zoom={17} className="mapa-arena">
                        <TileLayer attribution="&copy; OpenStreetMap contributors"
                            url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png" />
                        <Marker icon={iconeMarcador} position={[arenaSelecionada.latitude, arenaSelecionada.longitude]} />
                    </MapContainer>}
                </section>
            </div>
        </>}
    </div>
}

function EditarArena({ arena, cancelar, concluir }) {
    const [latitude, setLatitude] = useState(arena.latitude ?? '')
    const [longitude, setLongitude] = useState(arena.longitude ?? '')
    const [erro, setErro] = useState('')
    const [salvando, setSalvando] = useState(false)
    const posicaoValida = latitude !== '' && longitude !== '' &&
        Math.abs(latitude) <= 90 && Math.abs(longitude) <= 180

    async function salvar(event) {
        event.preventDefault()
        if (salvando) return
        const campos = new FormData(event.currentTarget)
        const dados = {
            nome: campos.get('nome').trim(),
            telefone: campos.get('telefone').trim(),
            descricao: campos.get('descricao').trim(),
            endereco: campos.get('endereco').trim(),
            latitude: Number(latitude),
            longitude: Number(longitude),
            percentualTaxaReserva: Number(campos.get('taxa'))
        }
        if (!dados.nome || !dados.endereco || !posicaoValida) {
            setErro('Confira nome, endereço e localização.')
            return
        }
        setErro('')
        setSalvando(true)
        try {
            const resposta = await requisicaoApi(url + '/arenas/' + arena.id, {
                method: 'PUT',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(dados)
            })
            if (!resposta.ok) throw new Error(resposta.status === 403
                ? 'Você não tem permissão para editar esta arena.'
                : 'Não foi possível salvar a arena. Confira os dados e tente novamente.')
            concluir(await resposta.json())
        } catch (falha) {
            setErro(falha.message)
        } finally {
            setSalvando(false)
        }
    }

    return <>
        <h1>Editar arena</h1>
        <form className="formulario-arena" onSubmit={salvar}>
            <fieldset className="gestao-form-grade" disabled={salvando}>
                <legend>Dados e contato</legend>
                <Campo rotulo="Nome"><input name="nome" required maxLength={255} defaultValue={arena.nome} /></Campo>
                <Campo rotulo="Telefone"><input name="telefone" type="tel" maxLength={255} defaultValue={arena.telefone} /></Campo>
                <Campo rotulo="Descrição"><textarea name="descricao" rows={3} maxLength={1000} defaultValue={arena.descricao} /></Campo>
                <Campo rotulo="Taxa padrão de reserva (%)"><input name="taxa" type="number" required
                    min="0" max="100" step="0.01" defaultValue={arena.percentualTaxaReserva} /></Campo>
            </fieldset>
            <fieldset className="gestao-form-grade" disabled={salvando}>
                <legend>Endereço e localização</legend>
                <Campo rotulo="Endereço completo"><input name="endereco" required maxLength={255} defaultValue={arena.endereco} /></Campo>
                <Campo rotulo="Latitude"><input type="number" required min="-90" max="90" step="any"
                    value={latitude} onChange={e => setLatitude(e.target.value)} /></Campo>
                <Campo rotulo="Longitude"><input type="number" required min="-180" max="180" step="any"
                    value={longitude} onChange={e => setLongitude(e.target.value)} /></Campo>
            </fieldset>
            <p>Ao alterar o endereço, ajuste as coordenadas ou arraste o marcador até a arena.</p>
            {posicaoValida && <MapContainer key={latitude + ',' + longitude} center={[Number(latitude), Number(longitude)]}
                zoom={17} className="mapa-arena">
                <TileLayer attribution="&copy; OpenStreetMap contributors" url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png" />
                <Marker icon={iconeMarcador} draggable={!salvando} position={[Number(latitude), Number(longitude)]}
                    eventHandlers={{ dragend: e => {
                        const ponto = e.target.getLatLng()
                        setLatitude(ponto.lat.toFixed(7))
                        setLongitude(ponto.lng.toFixed(7))
                    } }} />
            </MapContainer>}
            <Aviso erro>{erro}</Aviso>
            <div className="gestao-acoes">
                <Botao variante="secundario" disabled={salvando} onClick={cancelar}>Cancelar</Botao>
                <Botao type="submit" disabled={salvando}>{salvando ? 'Salvando…' : 'Salvar arena'}</Botao>
            </div>
        </form>
    </>
}

export default Arena
