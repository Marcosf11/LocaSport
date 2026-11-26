import { useEffect, useState } from 'react';
import { Modal, ScrollView, Text, View } from 'react-native';
import { consultarCheckoutCartao } from '../auth';
import { useAcompanharCartao } from '../checkoutCartao';
import { moeda, normalizar } from '../cliente';
import CheckoutCartao, { nomesCartao } from './CheckoutCartao';
import { Acao, Estado } from './Cliente';
import base from './Cliente.styles';
import styles from './PixReservaModal.styles';

export default function CartaoReservaModal({ reserva, onFechar }) {
  const [checkout, setCheckout] = useState(null);
  const [erro, setErro] = useState('');
  const [tentativa, setTentativa] = useState(0);

  useEffect(() => {
    let ativo = true;
    consultarCheckoutCartao(reserva.id).then(dados => {
      if (ativo) setCheckout(dados);
    }).catch(falha => {
      if (ativo) setErro(falha.message);
    });
    return () => { ativo = false; };
  }, [reserva.id, tentativa]);

  const status = normalizar(checkout?.statusPagamento);
  useAcompanharCartao(reserva.id, status === 'pendente' ? checkout.mercadoPagoOrderId : null, setCheckout);

  const confirmada = status === 'aprovado' && normalizar(checkout?.statusReserva) === 'confirmada';

  return <Modal transparent animationType="fade" onRequestClose={onFechar}>
    <View style={styles.fundo}>
      <View style={styles.cartao} accessibilityViewIsModal>
        <ScrollView contentContainerStyle={styles.conteudo}>
          <Text style={base.titulo}>{confirmada ? 'Reserva confirmada' : nomesCartao[checkout?.metodoPagamento] || 'Pagamento com cartão'}</Text>
          <Text style={base.texto}>Reserva nº {reserva.id} · {reserva.quadra}</Text>
          {checkout ? (
            <>
              <Text style={base.texto}>Taxa de reserva: {moeda.format(checkout.valorTaxa)}</Text>
              <CheckoutCartao checkoutUrl={checkout.checkoutUrl} status={status} />
              {status === 'aprovado' && !confirmada &&
                <Text style={base.secundario}>Consulte o status da reserva ao fechar esta janela.</Text>}
            </>
          ) : <Estado carregando={!erro} erro={erro} carregar={() => {
            setErro('');
            setTentativa(valor => valor + 1);
          }} />}
        </ScrollView>
        <Acao titulo="Fechar" onPress={onFechar} />
      </View>
    </View>
  </Modal>;
}
