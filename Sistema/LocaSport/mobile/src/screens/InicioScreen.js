import { useContext, useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { FlatList, KeyboardAvoidingView, Modal, Platform, Pressable, ScrollView, Text, TextInput, View } from 'react-native';
import Ionicons from '@expo/vector-icons/Ionicons';
import { router } from 'expo-router';
import * as Location from 'expo-location';
import { useSessao } from '../../App';
import { consultarHorariosDisponiveis, listarQuadrasDisponiveis, requisicaoAutenticada } from '../auth';
import { dataBrasileira, distanciaKm, filtrarQuadras, horaCurta, normalizar, useConsulta } from '../cliente';
import { cores } from '../tema';
import { NotificacoesContexto } from '../notificacoes';
import { Acao, CabecalhoInterno, Estado } from './Cliente';
import base from './Cliente.styles';
import styles from './InicioScreen.styles';
import Mapa from './Mapa';
import FavoritosConteudo from './FavoritosConteudo';
import CatalogoCard from './CatalogoCard';
import CalendarioReserva from './CalendarioReserva';

const filtrosVazios = { modalidade: '', precoMinimo: '', preco: '', distancia: '', data: '', hora: '' };
const listarFavoritos = () => requisicaoAutenticada('/api/cliente/favoritos', 'GET');

function validar(filtros) {
  const { data, hora, precoMinimo, preco, distancia } = filtros;
  if ([precoMinimo, preco, distancia].some(valor => valor && !/^\d+(\.\d+)?$/.test(valor))) {
    return 'Informe um preço e uma distância válidos.';
  }
  if (precoMinimo && preco && Number(precoMinimo) > Number(preco)) {
    return 'O valor mínimo deve ser menor ou igual ao máximo.';
  }
  if (data) {
    const dia = new Date(data + 'T00:00:00Z');
    if (!/^\d{4}-\d{2}-\d{2}$/.test(data) || !Number.isFinite(dia.getTime()) || dia.toISOString().slice(0, 10) !== data) {
      return 'Selecione uma data válida.';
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
  const [seletor, setSeletor] = useState('');
  const [avisoFavorito, setAvisoFavorito] = useState('');
  const [mapa, setMapa] = useState(false);
  const [rascunho, setRascunho] = useState(filtrosVazios);
  const [filtros, setFiltros] = useState(filtrosVazios);
  const [erroFiltro, setErroFiltro] = useState('');
  const [erroFavorito, setErroFavorito] = useState('');
  const [salvando, setSalvando] = useState(false);
  const [revisao, setRevisao] = useState(0);
  const [consulta, setConsulta] = useState(null);
  const travaFavorito = useRef(false);
  const travaLocal = useRef(false);
  const { dados: quadras } = catalogo;
  const { data, hora } = filtros;
  const modalidade = useMemo(() => new Map(quadras.filter(q => q.modalidade?.trim())
    .map(q => [normalizar(q.modalidade), q.modalidade.trim()])), [quadras]);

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
      .then(() => { if (ativa) setConsulta({ data, hora, quadras, revisao, ids }); })
      .catch(falha => {
        if (ativa) setConsulta({ data, hora, quadras, revisao, erro: falha.message });
        ativa = false;
      });
    return () => { ativa = false; };
  }, [data, hora, quadras, revisao]);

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
    setAvisoFavorito('');
    const marcado = favoritos.dados.includes(id);
    try {
      await requisicaoAutenticada(`/api/cliente/favoritos/${id}`, marcado ? 'DELETE' : 'PUT');
      setAvisoFavorito(marcado ? "Quadra removida dos favoritos." : "Quadra adicionada aos favoritos.");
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
    for (const campo of ['precoMinimo', 'preco', 'distancia', 'data', 'hora']) {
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

  const resultadoData = consulta?.data === data && consulta?.hora === hora && consulta?.quadras === quadras && consulta?.revisao === revisao ? consulta : null;
  const esperandoData = !somenteFavoritos && !!data && !resultadoData;
  const erro = catalogo.erro || (somenteFavoritos ? favoritos.erro : resultadoData?.erro);
  const exibidos = useMemo(() => somenteFavoritos
    ? quadras.filter(q => favoritos.dados.includes(q.id))
    : filtrarQuadras(quadras, busca, filtros, ordem, localizacao)
      .filter(q => (!filtros.precoMinimo || (q.preco != null && Number(q.preco) >= Number(filtros.precoMinimo))) &&
        (!data || resultadoData?.ids?.has(q.id))),
    [somenteFavoritos, quadras, favoritos.dados, busca, filtros, ordem, localizacao, data, resultadoData]);
  const carregando = catalogo.carregando || esperandoData || (somenteFavoritos && favoritos.carregando);
  const recarregar = () => { catalogo.carregar(); favoritos.carregar(); setRevisao(valor => valor + 1); };

  function abrir(quadra) {
    router.push({ pathname: '/quadra/[id]', params: {
      id: String(quadra.id), ...(data ? { data } : {}), ...(hora ? { hora } : {}),
    } });
  }

  if (somenteFavoritos) {
    return (
      <FavoritosConteudo quadras={exibidos} total={favoritos.carregando || favoritos.erro ? null : favoritos.dados.length}
        localizacao={localizacao} carregando={carregando} erro={erro} erroAoRemover={erroFavorito} aviso={avisoFavorito}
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
        data={erro || mapa ? [] : exibidos}
        keyExtractor={item => String(item.id)}
        keyboardShouldPersistTaps="handled"
        contentContainerStyle={styles.conteudo}
        refreshing={catalogo.carregando && quadras.length > 0}
        onRefresh={recarregar}
        ItemSeparatorComponent={Separador}
        ListHeaderComponent={<>
          <View style={styles.intro}>
            <Pressable style={styles.local} accessibilityRole="button" disabled={buscandoLocal} onPress={() => localizar()}>
              <Ionicons name="location-outline" size={19} color={cores.verdeEscuro} />
              <Text style={styles.localTexto}>{buscandoLocal ? 'Localizando…' : rotuloLocal}</Text>
            </Pressable>
            <Text style={styles.titulo} accessibilityRole="header">Encontre sua quadra</Text>
            <View style={styles.buscaLinha}>
              <View style={styles.busca}>
                <Ionicons name="search-outline" size={20} color={cores.rotulo} />
                <TextInput style={styles.entradaBusca} value={busca} onChangeText={setBusca}
                  placeholder="Nome da quadra ou arena" placeholderTextColor={cores.textoSecundario}
                  returnKeyType="search" accessibilityLabel="Pesquisar quadras e arenas" />
                {!!busca && <Pressable style={styles.iconeBotao} accessibilityRole="button" accessibilityLabel="Limpar pesquisa"
                  onPress={() => setBusca('')}><Ionicons name="close" size={20} color={cores.azulEscuro} /></Pressable>}
              </View>
              <Pressable style={styles.filtroBotao} accessibilityRole="button" accessibilityLabel="Abrir filtros" accessibilityState={{ expanded: painel }}
                onPress={() => { setRascunho(filtros); setErroFiltro(''); setPainel(true); }}>
                <Ionicons name="options-outline" size={21} color={cores.branco} />
              </Pressable>
            </View>
            <ScrollView horizontal showsHorizontalScrollIndicator={false} keyboardShouldPersistTaps="handled"
              contentContainerStyle={styles.categorias}>
              {[['', 'Todos'], ...modalidade].map(([id, nome]) =>
                <Acao key={id} titulo={nome} icone={iconeModalidade(id)} ativo={filtros.modalidade === id}
                  onPress={() => setFiltros(anterior => ({ ...anterior, modalidade: id }))} />)}
            </ScrollView>
          </View>
          <View style={styles.controles}>
            <View style={base.linha}>
              <Acao titulo="Lista" icone="list-outline" ativo={!mapa} onPress={() => setMapa(false)} />
              <Acao titulo="Mapa" icone="map-outline" ativo={mapa} onPress={() => setMapa(true)} />
            </View>
            <Text style={base.secundario}>Ordenar por</Text>
            <View style={base.linha}>
              {['Proximidade', 'Preço', 'Avaliação'].map(item =>
                <Acao key={item} titulo={item} ativo={ordem === item} onPress={() => setOrdem(item)} />)}
            </View>
            {!carregando && !erro && <Text style={base.secundario} accessibilityLiveRegion="polite">
              {exibidos.length} {exibidos.length === 1 ? 'quadra encontrada' : 'quadras encontradas'}
            </Text>}
            {mapa && !carregando && !erro && exibidos.length > 0 && <Mapa quadras={exibidos} />}
          </View>
          {!!avisoFavorito && <Text style={styles.aviso} accessibilityLiveRegion="polite">{avisoFavorito}</Text>}
          <Estado erro={erroFavorito} />
          <Estado erro={favoritos.erro} carregar={favoritos.carregar} />
        </>}
        ListEmptyComponent={carregando && !erro ? <CatalogoSkeleton /> : mapa && !erro && exibidos.length ? null :
          <Estado erro={erro} carregar={recarregar} vazio="Nenhuma quadra encontrada. Ajuste a pesquisa ou os filtros." />}
        renderItem={({ item }) => <CatalogoCard quadra={item} distancia={item.distancia ?? distanciaKm(localizacao, item)}
          favorito={favoritos.dados.includes(item.id)} bloqueado={salvando || favoritos.carregando || !!favoritos.erro}
          onFavorito={() => alternarFavorito(item.id)} onAbrir={() => abrir(item)} />}
      />
      {painel && <Modal transparent animationType="slide" onRequestClose={() => { setPainel(false); setSeletor(''); }}>
        <KeyboardAvoidingView style={styles.modalFundo} behavior={Platform.OS === 'ios' ? 'padding' : undefined}>
          <View style={styles.modalPainel} accessibilityViewIsModal>
            <View style={styles.modalCabecalho}>
              <Text style={styles.titulo} accessibilityRole="header">Filtros</Text>
              <Pressable style={styles.iconeBotao} accessibilityRole="button" accessibilityLabel="Fechar filtros"
                onPress={() => { setPainel(false); setSeletor(''); }}><Ionicons name="close" size={24} color={cores.azulEscuro} /></Pressable>
            </View>
            <ScrollView keyboardShouldPersistTaps="handled" contentContainerStyle={styles.modalConteudo}>
              <Text style={styles.rotulo}>Modalidade</Text>
              <View style={base.linha}>
                {[['', 'Todos'], ...modalidade].map(([id, nome]) => <Acao key={id} titulo={nome} ativo={rascunho.modalidade === id}
                  onPress={() => setRascunho(anterior => ({ ...anterior, modalidade: id }))} />)}
              </View>
              <Text style={styles.rotulo}>Faixa da tarifa inicial</Text>
              <View style={styles.faixa}>
                <CampoFiltro campo="precoMinimo" titulo="De (R$)" teclado="decimal-pad" {...{ rascunho, setRascunho }} />
                <CampoFiltro campo="preco" titulo="Até (R$)" teclado="decimal-pad" {...{ rascunho, setRascunho }} />
              </View>
              <CampoFiltro campo="distancia" titulo="Distância máxima (km)" teclado="decimal-pad"
                editavel={!!localizacao} {...{ rascunho, setRascunho }} />
              {!localizacao && <Text style={base.secundario}>Ative a localização para filtrar por distância.</Text>}
              <Text style={styles.rotulo}>Disponibilidade</Text>
              <Text style={base.secundario}>Horário inicial para uma reserva de 1 hora.</Text>
              <View style={base.linha}>
                <Acao titulo={rascunho.data ? dataBrasileira(rascunho.data) : 'Selecionar data'} icone="calendar-outline"
                  onPress={() => setSeletor(seletor === 'data' ? '' : 'data')} />
                <Acao titulo={rascunho.hora || 'Selecionar horário'} icone="time-outline" disabled={!rascunho.data}
                  onPress={() => setSeletor(seletor === 'hora' ? '' : 'hora')} />
              </View>
              {seletor === 'data' && <CalendarioFiltro data={rascunho.data} fechar={() => setSeletor('')}
                selecionar={data => {
                  setRascunho(anterior => ({ ...anterior, data }));
                  setSeletor('');
                }} />}
              {seletor === 'hora' && <SeletorHora hora={rascunho.hora} selecionar={hora =>
                setRascunho(anterior => ({ ...anterior, hora }))} />}
              {!!rascunho.data && <Acao titulo="Limpar data e horário" onPress={() => {
                setRascunho(anterior => ({ ...anterior, data: '', hora: '' })); setSeletor('');
              }} />}
              {!!erroFiltro && <Text style={base.erro} accessibilityRole="alert">{erroFiltro}</Text>}
            </ScrollView>
            <View style={styles.modalAcoes}>
              <Acao titulo="Limpar filtros" onPress={() => {
                setFiltros(filtrosVazios); setRascunho(filtrosVazios); setErroFiltro(''); setSeletor(''); setPainel(false);
              }} />
              <Acao titulo="Aplicar filtros" destaque onPress={() => { aplicar(); setSeletor(''); }} />
            </View>
          </View>
        </KeyboardAvoidingView>
      </Modal>}
    </View>
  );
}

const dois = valor => String(valor).padStart(2, '0');

function CalendarioFiltro({ data, fechar, selecionar }) {
  const hoje = new Date();
  hoje.setHours(0, 0, 0, 0);
  const selecionada = data ? new Date(data + 'T00:00:00') : hoje;
  return <CalendarioReserva embutido titulo="Data disponível" hoje={hoje} selecionada={selecionada} onFechar={fechar}
    onSelecionar={dia => selecionar([dia.getFullYear(), dois(dia.getMonth() + 1), dois(dia.getDate())].join('-'))} />;
}

function SeletorHora({ hora, selecionar }) {
  const [horas = '00', minutos = '00'] = (hora || '').split(':').filter(Boolean);
  return <View>
    {[['Hora inicial', 24, horas, valor => selecionar(valor + ':' + minutos)],
      ['Minuto', 60, minutos, valor => selecionar(horas + ':' + valor)]].map(([rotulo, total, atual, mudar]) =>
      <View key={rotulo}>
        <Text style={styles.rotulo}>{rotulo}</Text>
        <ScrollView horizontal keyboardShouldPersistTaps="handled" contentContainerStyle={styles.categorias}>
          {Array.from({ length: total }, (_, i) => <Acao key={i} titulo={dois(i)} ativo={!!hora && atual === dois(i)}
            onPress={() => mudar(dois(i))} />)}
        </ScrollView>
      </View>)}
    {!!hora && <Acao titulo="Qualquer horário" onPress={() => selecionar('')} />}
  </View>;
}

function iconeModalidade(id) {
  if (/fut|society/.test(id)) return 'football-outline';
  if (/basquete/.test(id)) return 'basketball-outline';
  if (/tenis|padel/.test(id)) return 'tennisball-outline';
  if (/volei/.test(id)) return 'volleyball-outline';
  return id ? 'fitness-outline' : 'apps-outline';
}

function CatalogoSkeleton() {
  return <View accessibilityRole="progressbar" accessibilityLabel="Carregando quadras"
    style={styles.skeleton}><View style={styles.skeletonCapa} /><View style={styles.skeletonLinha} /><View style={styles.skeletonLinha} /></View>;
}

function Separador() {
  return <View style={styles.separador} />;
}

function CampoFiltro({ campo, titulo, teclado, editavel = true, rascunho, setRascunho }) {
  const emFaixa = campo === 'preco' || campo === 'precoMinimo';
  return <View style={emFaixa ? styles.campoFaixa : undefined}>
    <Text style={base.secundario}>{titulo}</Text>
    <TextInput style={[base.campo, !editavel && base.desabilitado]} editable={editavel}
      accessibilityLabel={titulo}
      keyboardType={teclado} value={rascunho[campo]}
      onChangeText={valor => setRascunho(anterior => ({ ...anterior, [campo]: valor }))} />
  </View>;
}
