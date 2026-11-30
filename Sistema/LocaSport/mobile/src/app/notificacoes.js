import { useCallback, useContext, useRef, useState } from 'react';
import { FlatList, Text, View } from 'react-native';
import { router, useFocusEffect } from 'expo-router';
import { requisicaoAutenticada } from '../auth';
import { Acao, Cabecalho, Estado } from '../screens/Cliente';
import styles from '../screens/Cliente.styles';
import { NotificacoesContexto, dataHoraReserva } from '../notificacoes';

export default function Notificacoes() {
  const { dados, carregando, erro, carregar, naoLidas } = useContext(NotificacoesContexto);
  const [ocupado, setOcupado] = useState(false);
  const [falha, setFalha] = useState('');
  const enviando = useRef(false);

  useFocusEffect(useCallback(() => { carregar(); }, [carregar]));

  async function marcar(id) {
    if (enviando.current) return;
    enviando.current = true;
    setOcupado(true);
    setFalha('');
    try {
      await requisicaoAutenticada(id ? `/api/cliente/notificacoes/${id}/lida` : '/api/cliente/notificacoes/lidas', 'PUT');
      await carregar();
    } catch (erroEnvio) {
      setFalha(erroEnvio.message);
    } finally {
      enviando.current = false;
      setOcupado(false);
    }
  }

  return <View style={styles.fundo}>
    <Cabecalho titulo="Notificações">
      <Acao titulo="Voltar" icone="arrow-back" onPress={() => router.canGoBack() ? router.back() : router.replace('/')} />
    </Cabecalho>
    <FlatList data={dados} keyExtractor={n => String(n.id)} onRefresh={carregar} refreshing={carregando}
      contentContainerStyle={styles.conteudo}
      ListHeaderComponent={<>
        <Acao titulo="Marcar todas como lidas" disabled={ocupado || carregando || !naoLidas} onPress={() => marcar()} />
        {!!falha && <Text style={styles.erro}>{falha}</Text>}
        {!!erro && dados.length > 0 && <Estado erro={erro} carregar={carregar} />}
      </>}
      ListEmptyComponent={<Estado carregando={carregando} erro={erro} carregar={carregar} vazio="Você ainda não possui notificações" />}
      renderItem={({ item }) => <View style={[styles.painel, !item.lida && styles.notificacaoNaoLida]}>
        <Text style={styles.titulo}>{item.titulo}</Text>
        <Text style={styles.secundario}>{dataHoraReserva(item.dataCriacao)}{item.lida ? '' : ' · Não lida'}</Text>
        <Text style={styles.texto}>{item.mensagem}</Text>
        {!item.lida && <Acao titulo="Marcar como lida" disabled={ocupado} onPress={() => marcar(item.id)} />}
        {!!item.reservaId && <Acao titulo="Visualizar reserva" onPress={() =>
          router.push({ pathname: '/reserva/[id]', params: { id: item.reservaId } })} />}
      </View>} />
  </View>;
}



