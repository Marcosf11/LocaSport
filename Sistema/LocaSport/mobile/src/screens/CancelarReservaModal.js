import { useEffect, useRef, useState } from 'react';
import { Modal, ScrollView, Text, TextInput, View } from 'react-native';
import { requisicaoAutenticada } from '../auth';
import { moeda } from '../cliente';
import { Acao, Estado } from './Cliente';
import styles from './Cliente.styles';

export const consultarCancelamento = id => requisicaoAutenticada(`/reservas/${id}/previa-cancelamento`, 'GET');

export default function CancelarReservaModal({ id, fechar, concluido }) {
  const [previa, setPrevia] = useState(null);
  const [motivo, setMotivo] = useState('');
  const [erro, setErro] = useState('');
  const [versao, setVersao] = useState(0);
  const [ocupado, setOcupado] = useState(false);
  const enviando = useRef(false);

  useEffect(() => {
    let ativa = true;
    consultarCancelamento(id).then(resultado => {
      if (ativa) setPrevia(resultado);
    }).catch(falha => { if (ativa) setErro(falha.message); });
    return () => { ativa = false; };
  }, [id, versao]);

  async function confirmar() {
    if (enviando.current || !previa?.permitido || !motivo.trim()) return;
    enviando.current = true;
    setOcupado(true);
    setErro('');
    try {
      await requisicaoAutenticada(`/reservas/${id}/cancelamento`, 'POST', { motivo: motivo.trim(), previa });
      concluido();
    } catch {
      setErro('Não foi possível confirmar. As condições serão consultadas novamente. Revise os valores antes de confirmar.');
      setPrevia(null);
      setVersao(atual => atual + 1);
    } finally {
      enviando.current = false;
      setOcupado(false);
    }
  }

  const pago = Number(previa?.valorPago ?? 0) > 0;
  const semEstorno = pago && !previa?.direitoEstorno;
  return <Modal transparent visible animationType="fade" onRequestClose={() => { if (!ocupado) fechar(); }}>
    <View style={styles.fundoModalCancelamento}>
      <ScrollView keyboardShouldPersistTaps="handled" keyboardDismissMode="on-drag" style={styles.modalCancelamento}
        contentContainerStyle={styles.conteudo}>
        <Text style={styles.titulo}>{previa?.permitido && semEstorno ? 'Atenção! Cancelamento sem estorno' : 'Cancelar reserva?'}</Text>
        {!!erro && <Text accessibilityLiveRegion="polite" style={styles.erro}>{erro}</Text>}
        {!previa && !erro && <Estado carregando />}
        {previa && !previa.permitido && <Text style={styles.texto}>Esta reserva não pode mais ser cancelada.</Text>}
        {previa?.permitido && <>
          <Text style={styles.texto}>{semEstorno
            ? 'Faltam menos de 24 horas para o início. Ao prosseguir, a taxa paga não será devolvida. Deseja continuar?'
            : pago
              ? 'Sua reserva está dentro do prazo de cancelamento com direito ao estorno. A taxa será devolvida conforme o prazo da instituição financeira.'
              : 'Deseja cancelar esta reserva? Ainda não há pagamento confirmado.'}</Text>
          {pago && <Text style={semEstorno ? styles.erro : styles.titulo}>
            {semEstorno ? 'Taxa retida' : 'Valor do estorno'} {moeda.format(previa.valorPago)}
          </Text>}
          <Text style={styles.texto}>Motivo do cancelamento</Text>
          <TextInput accessibilityLabel="Motivo do cancelamento" value={motivo} onChangeText={setMotivo}
            editable={!ocupado} maxLength={500} multiline style={styles.campo} />
          <Acao titulo={ocupado ? 'Cancelando…' : semEstorno ? 'Cancelar sem estorno' : 'Confirmar cancelamento'}
            perigo disabled={ocupado || !motivo.trim()} onPress={confirmar} />
        </>}
        <Acao titulo="Manter reserva" disabled={ocupado} onPress={fechar} />
      </ScrollView>
    </View>
  </Modal>;
}

