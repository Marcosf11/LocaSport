import { useRef, useState } from 'react';
import { Linking, Pressable, Text, View } from 'react-native';
import styles from './ResumoReservaScreen.styles';

export const nomesCartao = {
  CARTAO_CREDITO: 'Cartão de crédito',
  CARTAO_DEBITO: 'Cartão de débito',
};

export default function CheckoutCartao({ checkoutUrl, status, onTentarNovamente }) {
  const [erro, setErro] = useState('');
  const [abrindo, setAbrindo] = useState(false);
  const aberturaEmAndamento = useRef(false);

  async function abrir() {
    if (aberturaEmAndamento.current) return;
    aberturaEmAndamento.current = true;

    try {
      setAbrindo(true);
      setErro('');
      const enderecoValido = /^https:\/\/(?:(?:www|sandbox)\.)?mercadopago\.com\.br(?::443)?\/checkout\/[^\s\\]+$/i;
      if (typeof checkoutUrl !== 'string' || !enderecoValido.test(checkoutUrl) || checkoutUrl !== checkoutUrl.trim()) {
        setErro('Endereço de checkout inválido.');
        return;
      }
      await Linking.openURL(checkoutUrl);
    } catch {
      setErro('Não foi possível abrir o Mercado Pago. Tente novamente.');
    } finally {
      aberturaEmAndamento.current = false;
      setAbrindo(false);
    }
  }

  return <View>
    {status === 'recusado' || status === 'expirado' ? (
      <>
        <Text accessibilityLiveRegion="polite" style={styles.pagamentoEncerrado}>
          {status === 'recusado' ? 'O pagamento de cartão foi recusado.' : 'O prazo deste pagamento terminou.'}
        </Text>
        {status === 'recusado' && onTentarNovamente && (
          <Pressable accessibilityRole="button" style={styles.botaoConfirmar} onPress={onTentarNovamente}>
            <Text style={styles.textoBotaoConfirmar}>Escolher forma de pagamento</Text>
          </Pressable>
        )}
      </>
    ) : status === 'aprovado' ? (
      <Text accessibilityLiveRegion="polite" style={styles.pagamentoAprovado}>Taxa de reserva paga com cartão.</Text>
    ) : (
      <>
        <Text style={styles.instrucaoPix}>
          Pague a taxa no checkout do Mercado Pago. Depois, volte ao LocaSport para acompanhar a confirmação.
        </Text>
        {!!checkoutUrl && <Pressable accessibilityRole="button" accessibilityState={{ busy: abrindo }}
          style={styles.botaoConfirmar} disabled={abrindo} onPress={abrir}>
          <Text style={styles.textoBotaoConfirmar}>Abrir Mercado Pago</Text>
        </Pressable>}
        <Text accessibilityLiveRegion="polite" style={styles.textoStatusCartao}>Aguardando confirmação do Mercado Pago.</Text>
      </>
    )}
    {!!erro && <Text accessibilityLiveRegion="polite" style={styles.textoErro}>{erro}</Text>}
  </View>;
}
