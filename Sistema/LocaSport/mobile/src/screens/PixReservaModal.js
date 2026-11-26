import { useEffect, useState } from 'react';
import { AppState, Image, Modal, ScrollView, Text, View } from 'react-native';
import * as Clipboard from 'expo-clipboard';
import { requisicaoAutenticada, verificarPagamentoPix } from '../auth';
import { moeda, normalizar } from '../cliente';
import { Acao, Estado } from './Cliente';
import base from './Cliente.styles';
import styles from './PixReservaModal.styles';

export default function PixReservaModal({ reserva, onFechar }) {
  const [resultado, setResultado] = useState(null);
  const [erro, setErro] = useState('');
  const [tentativa, setTentativa] = useState(0);
  const [agora, setAgora] = useState(Date.now);
  const [avisoCopia, setAvisoCopia] = useState('');

  useEffect(() => {
    let ativa = true;
    let emCurso = false;
    let temporizador;
    let orderId;
    let finalizado = false;

    async function atualizar() {
      if (!ativa || emCurso || finalizado) return;
      clearTimeout(temporizador);
      emCurso = true;
      try {
        if (orderId) {
          await verificarPagamentoPix(orderId).catch(() => {});
        }
        if (!ativa) return;
        const inicio = Date.now();
        const dados = await requisicaoAutenticada(`/api/pagamentos/reservas/${reserva.id}/pix`, 'GET');
        if (!ativa) return;
        orderId = dados.orderId;
        finalizado = normalizar(dados.statusPix) !== 'pendente' || !orderId;
        setResultado({ dados, prazo: inicio + dados.restanteMs });
        setErro('');
      } catch (falha) {
        if (ativa) setErro(falha.message);
      } finally {
        emCurso = false;
        if (ativa && !finalizado) temporizador = setTimeout(atualizar, 5000);
      }
    }

    atualizar();
    const relogio = setInterval(() => setAgora(Date.now()), 1000);
    const assinatura = AppState.addEventListener('change', estado => {
      if (estado === 'active') {
        setAgora(Date.now());
        atualizar();
      }
    });
    return () => {
      ativa = false;
      clearTimeout(temporizador);
      clearInterval(relogio);
      assinatura.remove();
    };
  }, [reserva.id, tentativa]);

  const pix = resultado?.dados;
  const faltam = resultado ? Math.max(0, Math.ceil((resultado.prazo - agora) / 1000)) : 0;
  const minutos = String(Math.floor(faltam / 60)).padStart(2, '0');
  const segundos = String(faltam % 60).padStart(2, '0');
  const statusPix = normalizar(pix?.statusPix);
  const statusReserva = normalizar(pix?.statusReserva);
  const pendente = statusPix === 'pendente' && statusReserva === 'pendente';
  const confirmado = statusPix === 'aprovado' && statusReserva === 'confirmada';
  const codigo = pendente && faltam > 0 ? pix.codigoPix : null;
  const imagem = pendente && faltam > 0 ? pix.qrCodeBase64 : null;

  async function copiar() {
    if (!codigo || Date.now() >= resultado.prazo) return;
    try {
      const copiou = await Clipboard.setStringAsync(codigo, { android: { isSensitive: true } });
      setAvisoCopia(copiou ? 'Código Pix copiado.' : 'Selecione o código para copiá-lo.');
    } catch {
      setAvisoCopia('Selecione o código para copiá-lo.');
    }
  }

  return (
    <Modal transparent animationType="fade" onRequestClose={onFechar}>
      <View style={styles.fundo}>
        <View style={styles.cartao} accessibilityViewIsModal>
          <ScrollView contentContainerStyle={styles.conteudo}>
            <Text style={base.titulo}>{confirmado ? 'Reserva confirmada' : 'Pagamento Pix'}</Text>
            <Text style={base.texto}>Reserva nº {reserva.id} · {reserva.quadra}</Text>
            <Text style={base.secundario}>{reserva.arena}</Text>
            <Estado carregando={!pix && !erro} erro={erro}
              carregar={() => setTentativa(valor => valor + 1)} />
            {confirmado ? <Text style={base.texto}>Taxa de reserva paga via Pix.</Text> : pix && (
              <>
                {pix.valorTaxa != null && <Text style={base.texto}>Taxa de reserva: {moeda.format(pix.valorTaxa)}</Text>}
                {pendente && faltam > 0 ? (
                  <>
                    <Text style={styles.prazo}>Tempo restante {minutos}:{segundos}</Text>
                    {!!imagem && <Image style={styles.qr} resizeMode="contain"
                      accessibilityLabel="QR Code Pix"
                      source={{ uri: imagem.startsWith('data:image/') ? imagem : `data:image/png;base64,${imagem}` }} />}
                    {codigo ? <>
                      <Text style={styles.codigo} selectable>{codigo}</Text>
                      <Acao titulo="Copiar código Pix" icone="copy-outline" destaque onPress={copiar} />
                      {!!avisoCopia && <Text accessibilityLiveRegion="polite" style={base.secundario}>{avisoCopia}</Text>}
                    </> : <Text style={base.secundario}>Código Pix indisponível.</Text>}
                  </>
                ) : <Text accessibilityLiveRegion="polite" style={base.texto}>
                  {statusPix === 'aprovado' ? 'Pix recebido. Consulte o status da reserva.' :
                    pendente ? 'Prazo encerrado. Aguardando o status final do Pix.' :
                      `Pix ${pix.statusPix?.toLowerCase() || 'indisponível'} · Reserva ${pix.statusReserva?.toLowerCase() || 'indisponível'}.`}
                </Text>}
              </>
            )}
          </ScrollView>
          <Acao titulo="Fechar" onPress={onFechar} />
        </View>
      </View>
    </Modal>
  );
}
