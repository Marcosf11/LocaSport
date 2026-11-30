import { useContext, useCallback, useEffect, useRef, useState } from 'react';
import { FlatList, Image, Platform, Pressable, Text, TextInput, View } from 'react-native';
import Ionicons from '@expo/vector-icons/Ionicons';
import { router } from 'expo-router';
import * as Location from 'expo-location';
import { useSessao } from '../../App';
import { consultarHorariosDisponiveis, listarQuadrasDisponiveis, requisicaoAutenticada } from '../auth';
import { distanciaKm, filtrarQuadras, horaCurta, moeda, normalizar, useConsulta } from '../cliente';
import { cores } from '../tema';
import { NotificacoesContexto } from '../notificacoes';
import { Acao, CabecalhoInterno, Estado } from './Cliente';
import base from './Cliente.styles';
import styles from './InicioScreen.styles';
import Mapa from './Mapa';
import FavoritosConteudo from './FavoritosConteudo';

const filtrosVazios = { modalidade: '', preco: '', distancia: '', data: '', hora: '' };
const listarFavoritos = () => requisicaoAutenticada('/api/cliente/favoritos', 'GET');

function validar(filtros) {
  const { data, hora, preco, distancia } = filtros;
  if ([preco, distancia].some(valor => valor && !/^\d+(\.\d+)?$/.test(valor))) {
    return 'Informe um preço e uma distância válidos.';
  }
  if (data) {
    const dia = new Date(data + 'T00:00:00Z');
    if (!/^\d{4}-\d{2}-\d{2}$/.test(data) || !Number.isFinite(dia.getTime()) || dia.toISOString().slice(0, 10) !== data) {
      return 'Informe uma data válida no formato AAAA-MM-DD.';
    }
    const hoje = new Date();
    hoje.setHours(0, 0, 0, 0);
    if (new Date(data + 'T00:00:00') < hoje) return 'Informe hoje ou uma data futura.';
  }
  if (hora && (!data || !/^([01]\d|2[0-3]):[0-5]\d$/.test(hora))) {
    return 'Informe uma data e um horário válido no formato HH:MM.';
  }
  return '';
}

export default function InicioScreen({ somenteFavoritos = false }) {
  const naoLidas = useContext(NotificacoesContexto)?.naoLidas ?? 0;
  const catalogo = useConsulta(listarQuadrasDisponiveis);
  const favoritos = useConsulta(listarFavoritos);
  const { localizacao, setLocalizacao } = useSessao();
  const [rotuloLocal, setRotuloLocal] = useState('Usar minha localização');
  const [buscandoLocal, setBuscandoLocal] = useState(false);
  const [busca, setBusca] = useState('');
  const [ordem, setOrdem] = useState('Proximidade');
  const [painel, setPainel] = useState(false);
  const [mapa, setMapa] = useState(false);
  const [rascunho, setRascunho] = useState(filtrosVazios);
  const [filtros, setFiltros] = useState(filtrosVazios);
  const [erroFiltro, setErroFiltro] = useState('');
  const [erroFavorito, setErroFavorito] = useState('');
  const [salvando, setSalvando] = useState(false);
  const [consulta, setConsulta] = useState(null);
  const travaFavorito = useRef(false);
  const travaLocal = useRef(false);
  const { dados: quadras } = catalogo;
  const { data, hora } = filtros;
  const modalidade = new Map(quadras.filter(q => q.modalidade).map(q => [normalizar(q.modalidade), q.modalidade]));

  useEffect(() => {
    if (!data) return;
    let ativa = true;
    let indice = 0;
    const ids = new Set();

    async function consultarLote() {
      while (ativa && indice < quadras.length) {
        const quadra = quadras[indice++];
        const horarios = await consultarHorariosDisponiveis(quadra.id, data, 1);
        if (horarios.some(valor => !hora || horaCurta(valor) === hora)) ids.add(quadra.id);
      }
    }

    Promise.all(Array.from({ length: Math.min(4, quadras.length) }, consultarLote))
      .then(() => { if (ativa) setConsulta({ data, hora, quadras, ids }); })
      .catch(falha => {
        if (ativa) setConsulta({ data, hora, quadras, erro: falha.message });
        ativa = false;
      });
    return () => { ativa = false; };
  }, [data, hora, quadras]);

  const localizar = useCallback(async permissaoInicial => {
    if (travaLocal.current) return;
    travaLocal.current = true;
    try {
      const permissao = permissaoInicial ?? await Location.requestForegroundPermissionsAsync();
      if (!permissao.granted) {
        setLocalizacao(null);
        if (permissao.status === 'denied') setRotuloLocal('Localização desativada');
        return;
      }
      setBuscandoLocal(true);
      const { coords } = await Location.getCurrentPositionAsync({ accuracy: Location.Accuracy.Balanced });
      setLocalizacao(coords);
      setRotuloLocal(`${coords.latitude.toFixed(3)}, ${coords.longitude.toFixed(3)}`);
      if (Platform.OS !== 'web') {
        const [endereco] = await Location.reverseGeocodeAsync(coords);
        const local = [endereco?.district, endereco?.city || endereco?.subregion].filter(Boolean).join(', ');
        if (local) setRotuloLocal(local);
      }
    } catch {
      setRotuloLocal(atual => atual === 'Usar minha localização' ? 'Localização indisponível' : atual);
    } finally {
      travaLocal.current = false;
      setBuscandoLocal(false);
    }
  }, [setLocalizacao]);

  useEffect(() => {
    if (somenteFavoritos) return;
    let ativa = true;
    Location.getForegroundPermissionsAsync().then(permissao => {
      if (ativa) localizar(permissao);
    }).catch(() => {
      if (ativa) setRotuloLocal('Localização indisponível');
    });
    return () => { ativa = false; };
  }, [localizar, somenteFavoritos]);

  async function alternarFavorito(id) {
    if (travaFavorito.current) return;
    travaFavorito.current = true;
    setSalvando(true);
    setErroFavorito('');
    const marcado = favoritos.dados.includes(id);
    try {
      await requisicaoAutenticada(`/api/cliente/favoritos/${id}`, marcado ? 'DELETE' : 'PUT');
      favoritos.setDados(ids => marcado ? ids.filter(item => item !== id) : [...new Set([...ids, id])]);
    } catch (falha) {
      setErroFavorito(falha.message);
    } finally {
      travaFavorito.current = false;
      setSalvando(false);
    }
  }

  function aplicar() {
    const proximos = { ...rascunho };
    for (const campo of ['preco', 'distancia', 'data', 'hora']) {
      proximos[campo] = proximos[campo].trim().replace(',', '.');
    }
    if (!localizacao) proximos.distancia = '';
    const erro = validar(proximos);
    setErroFiltro(erro);
    if (!erro) {
      setFiltros(proximos);
      setPainel(false);
    }
  }

  const resultadoData = consulta?.data === data && consulta?.hora === hora && consulta?.quadras === quadras ? consulta : null;
  const esperandoData = !somenteFavoritos && !!data && !resultadoData;
  const erro = catalogo.erro || (somenteFavoritos ? favoritos.erro : resultadoData?.erro);
  const exibidos = somenteFavoritos
    ? quadras.filter(q => favoritos.dados.includes(q.id))
    : filtrarQuadras(quadras, busca, filtros, ordem, localizacao)
      .filter(q => !data || resultadoData?.ids?.has(q.id));
  const carregando = catalogo.carregando || esperandoData || (somenteFavoritos && favoritos.carregando);
  const recarregar = () => { catalogo.carregar(); favoritos.carregar(); };

  function abrir(quadra) {
    router.push({ pathname: '/quadra/[id]', params: {
      id: String(quadra.id), ...(data ? { data } : {}), ...(hora ? { hora } : {}),
    } });
  }

  if (somenteFavoritos) {
    return (
      <FavoritosConteudo quadras={exibidos} total={favoritos.carregando || favoritos.erro ? null : favoritos.dados.length}
        localizacao={localizacao} carregando={carregando} erro={erro} erroAoRemover={erroFavorito}
        bloqueado={salvando || favoritos.carregando || !!favoritos.erro} recarregar={recarregar}
        onAbrir={abrir} onRemover={alternarFavorito} onExplorar={() => router.navigate('/')} />
    );
  }

  return (
    <View style={base.fundo}>
      <CabecalhoInterno>
        <Pressable style={base.voltarInterno} accessibilityRole="button"
          accessibilityLabel={naoLidas ? `Notificações, ${naoLidas} não lidas` : 'Notificações'}
          onPress={() => router.push('/notificacoes')}>
          <Ionicons name="notifications-outline" size={24} color={cores.branco} />
          {naoLidas > 0 && <View style={styles.badgeNotificacoes}>
            <Text style={styles.textoBadgeNotificacoes}>{naoLidas > 99 ? '99+' : naoLidas}</Text>
          </View>}
        </Pressable>
      </CabecalhoInterno>
      <FlatList
        data={erro ? [] : exibidos}
        keyExtractor={item => String(item.id)}
        keyboardShouldPersistTaps="handled"
        contentContainerStyle={base.conteudo}
        refreshing={catalogo.carregando && quadras.length > 0}
        onRefresh={recarregar}
        ItemSeparatorComponent={Separador}
        ListHeaderComponent={<>
          <View style={base.painel}>
            <Pressable style={styles.local} accessibilityRole="button" disabled={buscandoLocal} onPress={() => localizar()}>
              <Ionicons name="location-outline" size={19} color={cores.verdeEscuro} />
              <Text style={styles.localTexto}>{buscandoLocal ? 'Localizando…' : rotuloLocal}</Text>
            </Pressable>
            <Text style={base.titulo}>Encontre sua quadra</Text>
            <View style={styles.busca}>
              <Ionicons name="search-outline" size={20} color={cores.rotulo} />
              <TextInput style={styles.entradaBusca} value={busca} onChangeText={setBusca}
                placeholder="Nome da quadra ou arena" placeholderTextColor={cores.textoSecundario}
                accessibilityLabel="Pesquisar por nome da quadra ou arena" />
            </View>
            <View style={base.linha}>
              <Acao titulo="Filtros" icone="options-outline" ativo={painel || Object.values(filtros).some(Boolean)}
                onPress={() => setPainel(valor => !valor)} />
              <Acao titulo="Mapa" icone="map-outline" ativo={mapa} onPress={() => setMapa(valor => !valor)} />
            </View>
            {painel && <View style={base.painel}>
              <Text style={base.titulo}>Modalidade</Text>
              <View style={base.linha}>
                <Acao titulo="Todas" ativo={!rascunho.modalidade}
                  onPress={() => setRascunho(anterior => ({ ...anterior, modalidade: '' }))} />
                {[...modalidade].map(([id, nome]) => (
                  <Acao key={id} titulo={nome} ativo={rascunho.modalidade === id}
                    onPress={() => setRascunho(anterior => ({ ...anterior, modalidade: id }))} />
                ))}
              </View>
              <CampoFiltro campo="preco" titulo="Tarifa mínima até (R$)" teclado="decimal-pad" {...{ rascunho, setRascunho }} />
              <CampoFiltro campo="distancia" titulo="Distância máxima (km)" teclado="decimal-pad"
                editavel={!!localizacao} {...{ rascunho, setRascunho }} />
              {!localizacao && <Text style={base.secundario}>Ative a localização para filtrar por distância.</Text>}
              <CampoFiltro campo="data" titulo="Data disponível" placeholder="AAAA-MM-DD" {...{ rascunho, setRascunho }} />
              <CampoFiltro campo="hora" titulo="Horário inicial disponível (reserva de 1h)" placeholder="HH:MM" {...{ rascunho, setRascunho }} />
              {!!erroFiltro && <Text style={base.erro}>{erroFiltro}</Text>}
              <View style={base.linha}>
                <Acao titulo="Aplicar" destaque onPress={aplicar} />
                <Acao titulo="Limpar" onPress={() => {
                  setFiltros(filtrosVazios); setRascunho(filtrosVazios); setErroFiltro(''); setPainel(false);
                }} />
              </View>
            </View>}
            <Text style={base.secundario}>Ordenar por</Text>
            <View style={base.linha}>
              {['Proximidade', 'Preço', 'Avaliação'].map(item =>
                <Acao key={item} titulo={item} ativo={ordem === item} onPress={() => setOrdem(item)} />)}
            </View>
            {mapa && !carregando && !erro && <Mapa quadras={exibidos} />}
          </View>
          <Estado erro={erroFavorito || favoritos.erro} carregar={favoritos.carregar} />
        </>}
        ListEmptyComponent={<Estado carregando={carregando && !erro} erro={erro} carregar={recarregar}
          vazio="Nenhuma quadra encontrada." />}
        renderItem={({ item }) => <Card quadra={item} distancia={item.distancia ?? distanciaKm(localizacao, item)}
          favorito={favoritos.dados.includes(item.id)} bloqueado={salvando || favoritos.carregando || !!favoritos.erro}
          onFavorito={() => alternarFavorito(item.id)} onAbrir={() => abrir(item)} />}
      />
    </View>
  );
}

function Separador() {
  return <View style={styles.separador} />;
}

function CampoFiltro({ campo, titulo, placeholder, teclado, editavel = true, rascunho, setRascunho }) {
  return <View>
    <Text style={base.secundario}>{titulo}</Text>
    <TextInput style={[base.campo, !editavel && base.desabilitado]} editable={editavel}
      accessibilityLabel={titulo} placeholder={placeholder} placeholderTextColor={cores.textoSecundario}
      keyboardType={teclado} value={rascunho[campo]}
      onChangeText={valor => setRascunho(anterior => ({ ...anterior, [campo]: valor }))} />
  </View>;
}

function Card({ quadra, distancia, favorito, bloqueado, onFavorito, onAbrir }) {
  return <View style={styles.card}>
    <Pressable style={styles.cardPrincipal} accessibilityRole="button" onPress={onAbrir}>
      {quadra.fotoUrl ? <Image source={{ uri: quadra.fotoUrl }} style={styles.foto} /> :
        <View style={styles.foto}><Ionicons name="football-outline" size={26} color={cores.azulEscuro} /></View>}
      <View style={styles.cardInfo}>
        <Text style={styles.nome} numberOfLines={2}>{quadra.descricao}</Text>
        <Text style={base.secundario} numberOfLines={1}>{quadra.nomeArena}</Text>
        {!!quadra.enderecoArena && <Text style={base.secundario} numberOfLines={1}>{quadra.enderecoArena}</Text>}
        {(quadra.modalidade || distancia != null) && <Text style={base.secundario}>
          {[quadra.modalidade, distancia != null && `${distancia.toLocaleString('pt-BR', { maximumFractionDigits: 1 })} km`].filter(Boolean).join(' · ')}
        </Text>}
        <View style={base.linha}>
          <Text style={styles.valor}>{quadra.preco == null ? 'Consulte o preço' : `A partir de ${moeda.format(quadra.preco)}`}</Text>
          <Text style={base.avaliacao}>{quadra.notaMedia == null ? 'Sem avaliações' : `★ ${Number(quadra.notaMedia).toFixed(1)} (${quadra.totalAvaliacoes})`}</Text>
        </View>
      </View>
    </Pressable>
    <Pressable style={[styles.favorito, bloqueado && base.desabilitado]} accessibilityRole="button"
      accessibilityLabel={favorito ? 'Remover dos favoritos' : 'Adicionar aos favoritos'}
      accessibilityState={{ selected: favorito, disabled: bloqueado }} disabled={bloqueado} onPress={onFavorito}>
      <Ionicons name={favorito ? 'heart' : 'heart-outline'} size={23} color={favorito ? cores.erro : cores.azulEscuro} />
    </Pressable>
  </View>;
}
