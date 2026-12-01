import Ionicons from '@expo/vector-icons/Ionicons';
import { useMemo, useState } from 'react';
import { Pressable, SectionList, Text, TextInput, View } from 'react-native';
import { router } from 'expo-router';
import { requisicaoAutenticada } from '../auth';
import { horaCurta, normalizar, useConsulta } from '../cliente';
import {
  agruparPorMes, apresentarReserva, horarioReserva, lerDataFiltro, nomePagamento,
  useAtualizarReservas, useHorarioArena,
} from '../reservasCliente';
import { cores } from '../tema';
import { Acao, Cabecalho, Estado } from './Cliente';
import base from './Cliente.styles';
import { StatusReserva } from './ReservaVisual';
import styles from './ReservasCliente.styles';

const consultar = () => requisicaoAutenticada('/api/cliente/reservas', 'GET');
const abas = ['Próximas', 'Pendentes', 'Histórico'];
const padrao = { inicio: '', fim: '', status: '', pagamento: '' };
const tamanhoPagina = 20;

function OpcoesFiltro({ titulo, opcoes, selecionada, alterar }) {
  return <View style={styles.gruposFiltro}>
    <Text style={styles.rotulo}>{titulo}</Text>
    <View style={base.linha}>
      {['', ...opcoes].map(opcao => <Acao key={opcao} titulo={opcao || 'Todos'}
        ativo={selecionada === opcao} onPress={() => alterar(opcao)} />)}
    </View>
  </View>;
}

function Filtros({ filtros, opcoesStatus, opcoesPagamento, alterar, limpar, erro }) {
  return <View style={base.painel}>
    <View style={styles.linhaDatas}>
      {[['inicio', 'Data inicial'], ['fim', 'Data final']].map(([chave, rotulo]) => (
        <View key={chave} style={styles.entradaData}>
          <Text style={styles.rotulo}>{rotulo}</Text>
          <TextInput accessibilityLabel={rotulo + ' no formato dia, mês e ano'}
            placeholder="DD/MM/AAAA" placeholderTextColor={cores.textoSecundario}
            value={filtros[chave]} onChangeText={texto => alterar(chave, texto)}
            maxLength={10} autoCorrect={false} style={base.campo} />
        </View>
      ))}
    </View>
    {!!erro && <Text accessibilityLiveRegion="polite" style={base.erro}>{erro}</Text>}
    <OpcoesFiltro titulo="Status" opcoes={opcoesStatus} selecionada={filtros.status}
      alterar={valor => alterar('status', valor)} />
    <OpcoesFiltro titulo="Método de pagamento" opcoes={opcoesPagamento} selecionada={filtros.pagamento}
      alterar={valor => alterar('pagamento', valor)} />
    <Acao titulo="Limpar filtros" icone="close-circle-outline" onPress={limpar} />
  </View>;
}

function CardReserva({ item }) {
  const [ano, mes, dia] = item.data?.split('-') ?? [];
  return <View style={styles.card}>
    <View style={styles.resumoCard}>
      <View accessible accessibilityLabel={dia ? `${dia}/${mes}/${ano}` : 'Data indisponível'} style={styles.dataCard}>
        <Text style={styles.diaCard}>{dia || '—'}</Text>
        {dia && <Text style={styles.mesCard}>{mes}/{ano}</Text>}
      </View>
      <View style={styles.textoCard}>
        <Text style={styles.arena}>{item.arena || 'Arena indisponível'}</Text>
        <Text style={base.texto}>{item.quadra || 'Quadra indisponível'}</Text>
        <Text style={base.secundario}>{horarioReserva(item.inicio, item.fim)}</Text>
      </View>
    </View>
    <View style={styles.rodapeCard}>
      <StatusReserva>{item.rotulo}</StatusReserva>
      <Pressable accessibilityRole="button" accessibilityLabel={`Visualizar detalhes da reserva ${item.id}`}
        onPress={() => router.push({ pathname: '/reserva/[id]', params: { id: item.id } })} style={styles.link}>
        <Text style={styles.textoLink}>Visualizar detalhes</Text>
        <Ionicons name="chevron-forward" size={15} color={cores.verdeEscuro} />
      </Pressable>
    </View>
  </View>;
}

function opcoesComSelecao(reservas, chave, selecionada) {
  return [...new Set([...reservas.map(item => item[chave]), selecionada].filter(Boolean))].sort(
    (a, b) => a.localeCompare(b, 'pt-BR'),
  );
}

export default function ReservasScreen() {
  const { dados, carregando, erro, carregar } = useConsulta(consultar);
  useAtualizarReservas(carregar);
  const agora = useHorarioArena();
  const [aba, setAba] = useState(abas[0]);
  const [busca, setBusca] = useState('');
  const [aberto, setAberto] = useState(false);
  const [filtros, setFiltros] = useState(padrao);
  const [limite, setLimite] = useState(tamanhoPagina);
  const inicio = lerDataFiltro(filtros.inicio);
  const fim = lerDataFiltro(filtros.fim);
  const erroPeriodo = inicio === null || fim === null ? 'Informe datas válidas no formato DD/MM/AAAA.'
    : inicio && fim && inicio > fim ? 'A data final deve ser igual ou posterior à inicial.' : '';
  const classificadas = useMemo(() => dados.map(reserva => ({
    ...reserva, ...apresentarReserva(reserva, agora), pagamento: nomePagamento(reserva.formaPagamento),
  })), [agora, dados]);

  const filtradas = useMemo(() => {
    if (erroPeriodo) return [];
    const termo = normalizar(busca);
    return classificadas.filter(item => item.aba === aba
      && (normalizar(item.arena).includes(termo) || normalizar(item.quadra).includes(termo))
      && (!inicio || (item.data && item.data >= inicio))
      && (!fim || (item.data && item.data <= fim))
      && (!filtros.status || item.rotulo === filtros.status)
      && (!filtros.pagamento || item.pagamento === filtros.pagamento))
      .sort((a, b) => {
        if (!a.data || !b.data) return Number(!a.data) - Number(!b.data);
        const ordem = a.data.localeCompare(b.data) || horaCurta(a.inicio).localeCompare(horaCurta(b.inicio))
          || a.id - b.id;
        return aba === 'Histórico' ? -ordem : ordem;
      });
  }, [aba, busca, classificadas, erroPeriodo, filtros, fim, inicio]);
  const secoes = useMemo(() => agruparPorMes(filtradas.slice(0, limite)), [filtradas, limite]);
  const filtrosAtivos = Object.values(filtros).filter(Boolean).length;

  function alterarFiltro(chave, valor) {
    setFiltros(atual => ({ ...atual, [chave]: valor }));
    setLimite(tamanhoPagina);
  }

  return <View style={base.fundo}>
    <Cabecalho titulo="Minhas reservas" />
    <SectionList sections={erro ? [] : secoes} keyExtractor={item => String(item.id)}
      keyboardShouldPersistTaps="handled" stickySectionHeadersEnabled={false}
      contentContainerStyle={styles.conteudo} onRefresh={carregar} refreshing={carregando && dados.length > 0}
      ListHeaderComponent={<View style={styles.controles}>
        <View accessibilityRole="tablist" style={styles.abas}>
          {abas.map(nome => <Pressable key={nome} accessibilityRole="tab" accessibilityState={{ selected: nome === aba }}
            style={[styles.aba, nome === aba && styles.abaAtiva]} onPress={() => {
              setAba(nome);
              setFiltros(atual => ({ ...atual, status: '' }));
              setLimite(tamanhoPagina);
            }}>
            <Text style={[styles.textoAba, nome === aba && styles.textoAbaAtiva]}>{nome}</Text>
          </Pressable>)}
        </View>
        <View style={styles.busca}>
          <Ionicons name="search-outline" size={20} color={cores.azulEscuro} />
          <TextInput accessibilityLabel="Buscar por arena ou quadra" placeholder="Buscar por arena ou quadra"
            placeholderTextColor={cores.textoSecundario} returnKeyType="search" style={styles.entradaBusca}
            value={busca} onChangeText={texto => { setBusca(texto); setLimite(tamanhoPagina); }} />
        </View>
        <Pressable accessibilityRole="button" accessibilityState={{ expanded: aberto }}
          onPress={() => setAberto(!aberto)} style={[base.acao, styles.abrirFiltros, filtrosAtivos > 0 && base.acaoAtiva]}>
          <Ionicons name="options-outline" size={18} color={cores.azulEscuro} />
          <Text style={base.acaoTexto}>Filtros{filtrosAtivos ? ` (${filtrosAtivos})` : ''}</Text>
          <Ionicons name={aberto ? 'chevron-up' : 'chevron-down'} size={15} color={cores.azulEscuro} />
        </Pressable>
        {!aberto && !!erroPeriodo && <Text accessibilityLiveRegion="polite" style={base.erro}>{erroPeriodo}</Text>}
        {aberto && <Filtros filtros={filtros} erro={erroPeriodo} alterar={alterarFiltro}
          opcoesStatus={opcoesComSelecao(classificadas.filter(item => item.aba === aba), 'rotulo', filtros.status)}
          opcoesPagamento={opcoesComSelecao(classificadas, 'pagamento', filtros.pagamento)}
          limpar={() => { setFiltros(padrao); setLimite(tamanhoPagina); }} />}
      </View>}
      renderSectionHeader={({ section }) => <Text accessibilityRole="header" style={styles.mes}>{section.titulo}</Text>}
      renderItem={({ item }) => <CardReserva item={item} />}
      ListEmptyComponent={<Estado carregando={carregando} erro={erro} carregar={carregar}
        vazio={erroPeriodo ? '' : busca || filtrosAtivos
          ? 'Nenhuma reserva corresponde à busca ou aos filtros.'
          : dados.length ? 'Nenhuma reserva nesta aba.' : 'Você ainda não tem reservas.'} />}
      ListFooterComponent={!erro && limite < filtradas.length ? <View style={styles.mais}>
        <Acao titulo="Carregar mais reservas" onPress={() => setLimite(atual => atual + tamanhoPagina)} />
      </View> : null}
    />
  </View>;
}
