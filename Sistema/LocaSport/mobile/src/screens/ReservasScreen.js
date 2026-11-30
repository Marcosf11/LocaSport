import { useContext, useRef, useState } from 'react';
import { FlatList, Text, TextInput, View } from 'react-native';
import { requisicaoAutenticada } from '../auth';
import { dataBrasileira, horaCurta, normalizar, useConsulta } from '../cliente';
import { cores } from '../tema';
import { Acao, Cabecalho, Estado } from './Cliente';
import styles from './Cliente.styles';
import PixReservaModal from './PixReservaModal';
import CartaoReservaModal from './CartaoReservaModal';
import CancelarReservaModal from './CancelarReservaModal';
import { router } from 'expo-router';
import { NotificacoesContexto } from '../notificacoes';

const consultar = () => requisicaoAutenticada('/api/cliente/reservas', 'GET');
const estilosStatus = {
  confirmada: styles.confirmado, pendente: styles.pendente,
  cancelada: styles.cancelado, expirada: styles.cancelado,
};

export default function ReservasScreen() {
  const { dados, carregando, erro, carregar } = useConsulta(consultar);
  const [cancelando, setCancelando] = useState(null);
  const notificacoes = useContext(NotificacoesContexto);
  const [reservaPix, setReservaPix] = useState(null);
  const [reservaCartao, setReservaCartao] = useState(null);
  const [avaliando, setAvaliando] = useState(null);
  const [nota, setNota] = useState(0);
  const [comentario, setComentario] = useState('');
  const [enviando, setEnviando] = useState(false);
  const [erroEnvio, setErroEnvio] = useState('');
  const [sucesso, setSucesso] = useState('');
  const envio = useRef(false);

  async function salvar(id) {
    if (envio.current || !nota) return;
    envio.current = true;
    setEnviando(true);
    setErroEnvio('');
    try {
      await requisicaoAutenticada(`/api/cliente/reservas/${id}/avaliacao`, 'PUT', { nota, comentario: comentario.trim() });
      setSucesso('Avaliação salva.');
      setAvaliando(null);
    } catch (falha) {
      setErroEnvio(falha.message);
    } finally {
      envio.current = false;
      setEnviando(false);
    }
  }

  return <View style={styles.fundo}>
    <Cabecalho titulo="Minhas reservas" />
    {cancelando && <CancelarReservaModal id={cancelando} fechar={() => setCancelando(null)} concluido={() => {
      setCancelando(null);
      setSucesso('Reserva cancelada.');
      carregar();
      notificacoes.carregar();
    }} />}
    {reservaPix && <PixReservaModal reserva={reservaPix} onFechar={() => {
      setReservaPix(null);
      carregar();
    }} />}
    {reservaCartao && <CartaoReservaModal reserva={reservaCartao} onFechar={() => {
      setReservaCartao(null);
      carregar();
    }} />}
    <FlatList data={erro ? [] : dados} keyExtractor={r => String(r.id)}
      contentContainerStyle={styles.conteudo} onRefresh={carregar} refreshing={carregando && dados.length > 0}
      keyboardShouldPersistTaps="handled"
      ListHeaderComponent={sucesso ? <Text accessibilityLiveRegion="polite" style={styles.secundario}>{sucesso}</Text> : null}
      ListEmptyComponent={<Estado carregando={carregando} erro={erro} carregar={carregar} vazio="Você ainda não tem reservas." />}
      renderItem={({ item }) => <View style={styles.painel}>
        <View style={styles.linhaSeparada}>
          <Text style={[styles.titulo, styles.flex]}>{item.quadra}</Text>
          <Text style={[styles.status, estilosStatus[normalizar(item.status)]]}>{item.status || 'Status indisponível'}</Text>
        </View>
        <Text style={styles.secundario}>{item.arena}</Text>
        <Text style={styles.texto}>{dataBrasileira(item.data)} · {horaCurta(item.inicio)}–{horaCurta(item.fim)}</Text>
        <Acao titulo="Visualizar detalhes" onPress={() => router.push({ pathname: '/reserva/[id]', params: { id: item.id } })} />
        {item.podeCancelar && <Acao titulo="Cancelar reserva" perigo onPress={() => setCancelando(item.id)} />}
        {item.taxaPaga && <Text style={styles.secundario}>Taxa de reserva paga</Text>}
        {item.pixDisponivel && <Acao titulo="Retomar Pix" icone="qr-code-outline" destaque
          onPress={() => setReservaPix(item)} />}
        {item.cartaoPendente && <Acao titulo="Acompanhar pagamento com cartão" icone="card-outline" destaque
          onPress={() => setReservaCartao(item)} />}
        {item.podeAvaliar && avaliando !== item.id && <Acao titulo="Avaliar quadra" icone="star-outline"
          disabled={enviando} onPress={() => {
            setAvaliando(item.id); setNota(0); setComentario(''); setErroEnvio(''); setSucesso('');
          }} />}
        {avaliando === item.id && <>
          <Text style={styles.texto}>Nota da quadra</Text>
          <View style={styles.linha}>
            {[1, 2, 3, 4, 5].map(n => <Acao key={n} titulo={String(n)} icone="star-outline"
              ativo={n === nota} disabled={enviando} onPress={() => setNota(n)} />)}
          </View>
          <TextInput style={[styles.campo, styles.comentario]} accessibilityLabel="Comentário opcional"
            placeholder="Comentário opcional" placeholderTextColor={cores.textoSecundario}
            multiline maxLength={255} editable={!enviando} value={comentario} onChangeText={setComentario} />
          {!!erroEnvio && <Text style={styles.erro}>{erroEnvio}</Text>}
          <View style={styles.linha}>
            <Acao titulo="Salvar avaliação" destaque disabled={enviando || !nota} onPress={() => salvar(item.id)} />
            <Acao titulo="Voltar" disabled={enviando} onPress={() => setAvaliando(null)} />
          </View>
        </>}
      </View>} />
  </View>;
}
