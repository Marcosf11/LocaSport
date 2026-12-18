
import { useCallback, useEffect, useRef, useState } from 'react';

import {
  ActivityIndicator,
  AppState,
  Image,
  Modal,
  Pressable,
  ScrollView,
  Text,
  View,
} from 'react-native';

import {
  calcularOrcamentoPagamento,
  criarReserva,
  criarPagamento,
  verificarPagamentoPix,
  iniciarCheckoutCartao,
} from '../auth';
import CopiarPix from './CopiarPix';
import { acompanharPix } from '../pix';
import { CabecalhoInterno } from './Cliente';
import { LocalDaReserva, ValoresDaReserva } from './ResumoDadosReserva';
import styles from './ResumoReservaScreen.styles';
import CheckoutCartao, { nomesCartao } from './CheckoutCartao';
import { useAcompanharCartao } from '../checkoutCartao';


function statusDoPagamento(pagamento) {
  return (pagamento?.status?.descricao || '').toLowerCase();
}

function formatarMoeda(valor) {
  if (valor === null || valor === undefined || valor === '') {
    return 'Aguardando cálculo';
  }

  const numero = Number(valor);

  if (!Number.isFinite(numero)) {
    return 'Aguardando cálculo';
  }

  return numero.toLocaleString('pt-BR', {
    style: 'currency',
    currency: 'BRL',
  });
}

function formatarData(data) {
  if (!data) {
    return 'Data não informada';
  }

  const [ano, mes, dia] = data.split('-').map(Number);

  if (!ano || !mes || !dia) {
    return data;
  }

  return new Date(ano, mes - 1, dia).toLocaleDateString('pt-BR', {
    weekday: 'long',
    day: '2-digit',
    month: 'long',
    year: 'numeric',
  });
}

function imagemQrCode(base64) {
  if (!base64) {
    return null;
  }

  if (base64.startsWith('data:image')) {
    return base64;
  }

  return `data:image/png;base64,${base64}`;
}

function pagamentoDoCheckout(checkout) {
  return {
    ...checkout,
    status: { descricao: checkout.statusPagamento },
    reserva: { id: checkout.reservaId, status: { descricao: checkout.statusReserva } },
  };
}

export default function ResumoReservaScreen({
  dadosReserva,
  usuario,
  onVoltar,
  onVoltarInicio,
}) {
  const [metodoPagamento, setMetodoPagamento] = useState('PIX');
  const [reservaCriada, setReservaCriada] = useState(null);
  const [pagamento, setPagamento] = useState(null);
  const [confirmacaoFechada, setConfirmacaoFechada] = useState(false);
  const [orcamento, setOrcamento] = useState(null);
  const [carregandoOrcamento, setCarregandoOrcamento] = useState(true);
  const [carregando, setCarregando] = useState(false);
  const [erro, setErro] = useState('');
  const envioEmAndamento = useRef(false);
  const resultadoEnvio = useRef({ reserva: null, pagamentoGerado: false });

  const quadra = dadosReserva?.quadra;

  const nomeQuadra = quadra?.descricao || 'Quadra';
  const nomeArena = quadra?.nomeArena || 'Arena não informada';
  const endereco = quadra?.enderecoArena || 'Endereço não informado';

  // Consulta o orçamento antes de criar qualquer reserva ou pagamento.
  useEffect(() => {
    let ativo = true;

    async function consultarOrcamento() {
      setCarregandoOrcamento(true);
      setOrcamento(null);
      setErro('');

      try {
        if (!dadosReserva?.reserva) throw new Error('Não foi possível identificar os dados da reserva.');
        const resultado = await calcularOrcamentoPagamento(
          dadosReserva?.reserva
        );

        if (ativo) {
          setOrcamento(resultado);
        }
      } catch (falha) {
        if (ativo) {
          setErro(
            falha.message ||
            'Não foi possível calcular os valores da reserva.'
          );
        }
      } finally {
        if (ativo) {
          setCarregandoOrcamento(false);
        }
      }
    }

    consultarOrcamento();

    return () => {
      ativo = false;
    };
  }, [dadosReserva]);

  const semTaxa = orcamento?.percentualTaxa === 0;
  const confirmadaSemTaxa = semTaxa && reservaCriada?.status?.descricao?.toLowerCase() === 'confirmada';

  async function confirmarReserva() {
    if (
      confirmadaSemTaxa ||
      envioEmAndamento.current ||
      carregandoOrcamento ||
      pagamento ||
      resultadoEnvio.current.pagamentoGerado ||
      !orcamento
    ) {
      return;
    }

    envioEmAndamento.current = true;

    try {
      setCarregando(true);
      setErro('');
      let reserva = resultadoEnvio.current.reserva;

      if (!reserva) {
        reserva = await criarReserva(dadosReserva.reserva, orcamento.percentualTaxa);

        if (!reserva?.id) {
          throw new Error(
            'A reserva foi enviada, mas o servidor não retornou o identificador esperado.'
          );
        }

        resultadoEnvio.current.reserva = reserva;
        setReservaCriada(reserva);
      }

      if (semTaxa) {
        if (reserva.status?.descricao?.toLowerCase() !== 'confirmada') {
          throw new Error('Confirmação pendente. Consulte Minhas reservas.');
        }
        return;
      }

      if (metodoPagamento !== 'PIX') {
        const checkout = await iniciarCheckoutCartao(reserva.id, metodoPagamento);
        const novoPagamento = pagamentoDoCheckout(checkout);
        resultadoEnvio.current.pagamentoGerado = true;
        setPagamento(novoPagamento);
        return;
      }

      const novoPagamento = await criarPagamento({
        reserva: {
          id: reserva.id,
        },
        metodoPagamento,
      });

      if (!novoPagamento) {
        throw new Error('O servidor não retornou os dados do pagamento.');
      }

      resultadoEnvio.current.pagamentoGerado = true;
      setPagamento(novoPagamento);
    } catch (falha) {
      setErro(
        falha.message ||
        'Não foi possível processar a reserva e gerar o pagamento.'
      );
    } finally {
      envioEmAndamento.current = false;
      setCarregando(false);
    }
  }

  function escolherOutroPagamento() {
    resultadoEnvio.current.pagamentoGerado = false;
    setPagamento(null);
    setErro('');
  }

  const statusPagamento = statusDoPagamento(pagamento);
  const pagamentoAprovado = statusPagamento === 'aprovado';
  const cartao = !!nomesCartao[pagamento?.metodoPagamento];
  const reservaConfirmada = confirmadaSemTaxa || (pagamentoAprovado &&
    pagamento?.reserva?.status?.descricao?.toLowerCase() === 'confirmada');
  const reservaId = pagamento?.reserva?.id ?? reservaCriada?.id;
  const faixaHoraria = `${dadosReserva?.horarioInicial || '--:--'} às ${dadosReserva?.horarioFinal?.slice(0, 5) || '--:--'}`;
  const pagamentoEncerrado =
    statusPagamento === 'expirado' || statusPagamento === 'recusado';

  const [falhaPix, setFalhaPix] = useState(null);

  // Enquanto o Pix estiver pendente, consulta o status a cada 5 segundos.
  // Assim a reserva é confirmada mesmo que o webhook do Mercado Pago atrase.
  useEffect(() => {
    const orderId = pagamento?.mercadoPagoOrderId;

    if (!orderId || cartao || pagamentoAprovado || pagamentoEncerrado) {
      return undefined;
    }

    return acompanharPix(AppState, async ativo => {
      try {
        const atualizado = await verificarPagamentoPix(orderId);
        if (ativo()) setFalhaPix(null);
        if (ativo() && atualizado) {
          setPagamento((anterior) => ({ ...anterior, ...atualizado }));
        }
      } catch {
        if (ativo()) setFalhaPix(orderId);
      }
    });
  }, [pagamento?.mercadoPagoOrderId, cartao, pagamentoAprovado, pagamentoEncerrado]);

  const atualizarCartao = useCallback(checkout => setPagamento(pagamentoDoCheckout(checkout)), []);
  useAcompanharCartao(reservaId, cartao && !pagamentoAprovado && !pagamentoEncerrado
    ? pagamento.mercadoPagoOrderId : null, atualizarCartao);

  const qrCode = imagemQrCode(pagamento?.qrCodeBase64);

  // Após criar o pagamento, utiliza os valores retornados por ele.
  // Antes disso, apresenta os valores do orçamento calculado pelo backend.
  const valores = pagamento || orcamento;

  return (
    <View style={styles.tela}>
      {reservaConfirmada && !confirmacaoFechada && (
        <Modal transparent animationType="fade" onRequestClose={() => setConfirmacaoFechada(true)}>
          <View style={styles.fundoConfirmacao}>
            <View style={styles.cartaoConfirmacao} accessibilityViewIsModal>
              <ScrollView>
                <Text style={styles.titulo} accessibilityRole="header">Reserva confirmada</Text>
                <Text style={styles.pagamentoAprovado}>{semTaxa ? '✓ Sem pagamento antecipado' : '✓ Taxa de reserva paga ' + (cartao ? 'com cartão' : 'via Pix')}</Text>
                {reservaId != null && <Text style={styles.dado}>Reserva nº {reservaId}</Text>}
                <Text style={styles.nomeQuadra}>{nomeQuadra}</Text>
                <Text style={styles.nomeArena}>{nomeArena}</Text>
                <Text style={styles.endereco}>{endereco}</Text>
                <Text style={styles.dado}>{formatarData(dadosReserva?.data)}</Text>
                <Text style={styles.dado}>{faixaHoraria}</Text>
                {!semTaxa && <Text style={styles.dado}>Taxa paga: {formatarMoeda(valores?.valorTaxa)}</Text>}
                <Text style={styles.dado}>Restante na arena: {formatarMoeda(valores?.valorRestante)}</Text>
              </ScrollView>
              <Pressable style={styles.botaoConfirmar} accessibilityRole="button"
                onPress={() => setConfirmacaoFechada(true)}>
                <Text style={styles.textoBotaoConfirmar}>Fechar</Text>
              </Pressable>
            </View>
          </View>
        </Modal>
      )}
      <CabecalhoInterno onVoltar={pagamento || confirmadaSemTaxa ? onVoltarInicio : onVoltar} />

      <ScrollView
        showsVerticalScrollIndicator={false}
        contentContainerStyle={styles.conteudoRolagem}
      >
        <View style={styles.conteudo}>
          <Text style={styles.titulo}>
            {reservaConfirmada ? 'Reserva confirmada' : pagamento ? 'Pagamento da reserva' : 'Resumo da reserva'}
          </Text>

          {pagamentoAprovado ? (
            <Text style={reservaConfirmada ? styles.pagamentoAprovado : styles.pagamentoEncerrado}>
              {reservaConfirmada ? (cartao ? '✓ Taxa de reserva paga com cartão.' : '✓ Taxa de reserva paga via Pix.') :
                'Pagamento recebido. A reserva ainda consta como não confirmada. Consulte o status em Minhas reservas.'}
            </Text>
          ) : !pagamento && !confirmadaSemTaxa && (
            <Text style={styles.descricao}>Confira os dados da partida antes de prosseguir.</Text>
          )}

          <LocalDaReserva nomeQuadra={nomeQuadra} nomeArena={nomeArena} endereco={endereco}
            data={formatarData(dadosReserva?.data)} horario={faixaHoraria} duracao={dadosReserva?.duracaoHoras} />
          <ValoresDaReserva valores={valores} formatarMoeda={formatarMoeda}
            calculando={carregandoOrcamento && !pagamento} pago={pagamentoAprovado} encerrado={pagamentoEncerrado} />

          {!orcamento && !pagamento ? null : semTaxa ? (
            <Text style={styles.descricao}>Sem pagamento antecipado. Pague o valor integral na arena.</Text>
          ) : !pagamento ? (
            <View style={styles.cartao}>
              <Text style={styles.tituloSecao}>
                Forma de pagamento
              </Text>

              {Object.entries({ PIX: 'Pix', CARTAO_CREDITO: nomesCartao.CARTAO_CREDITO }).map(([metodo, nome]) => (
                <Pressable key={metodo} accessibilityRole="radio"
                  accessibilityState={{ checked: metodo === metodoPagamento }}
                  style={[styles.opcaoPagamento, metodo === metodoPagamento && styles.opcaoPagamentoSelecionada]}
                  disabled={carregando} onPress={() => setMetodoPagamento(metodo)}>
                  <View>
                    <Text style={styles.nomePagamento}>{nome}</Text>
                    <Text style={styles.descricaoPagamento}>
                      {metodo === 'PIX' ? 'Pagamento da taxa pelo aplicativo' : 'Checkout do Mercado Pago'}
                    </Text>
                  </View>
                  {metodo === metodoPagamento && <Text style={styles.selecionado}>✓</Text>}
                </Pressable>
              ))}
            </View>
          ) : cartao && !pagamentoAprovado ? (
            <View style={styles.cartao}>
              <Text style={styles.tituloSecao}>{nomesCartao[pagamento.metodoPagamento]}</Text>
              <CheckoutCartao checkoutUrl={pagamento.checkoutUrl} status={statusPagamento}
                onTentarNovamente={escolherOutroPagamento} />
            </View>
          ) : !pagamentoAprovado && (
            <View style={styles.cartao}>
              <Text style={styles.tituloSecao}>Pagamento Pix</Text>

              {pagamentoEncerrado ? (
                <Text style={styles.pagamentoEncerrado}>
                  Este Pix {statusPagamento === 'expirado' ? 'expirou' : 'foi recusado'}.
                  Faça uma nova reserva para gerar outro código.
                </Text>
              ) : (
                <>
                  <Text accessibilityLiveRegion="polite" style={styles.prazoPix}>
                    Você tem até 30 minutos a partir da criação da reserva para pagar o Pix.
                    Após esse prazo, a reserva expira.
                  </Text>
                  <Text style={styles.instrucaoPix}>
                    Escaneie o QR Code ou utilize o código Pix.
                  </Text>

                  {!!falhaPix && falhaPix === pagamento.mercadoPagoOrderId && (
                    <Text accessibilityLiveRegion="polite" style={styles.avisoPix}>
                      Não foi possível atualizar o status do Pix. Tentaremos novamente.
                    </Text>
                  )}

                  {!!qrCode && (
                    <Image source={{ uri: qrCode }} style={styles.qrCode} resizeMode="contain" />
                  )}

                  {!!pagamento.qrCodePix && (
                    <View style={styles.codigoPixContainer}>
                      <Text style={styles.rotuloCodigoPix}>Código Pix</Text>
                      <Text selectable style={styles.codigoPix}>{pagamento.qrCodePix}</Text>
                      <CopiarPix key={pagamento.qrCodePix} codigo={pagamento.qrCodePix} />
                    </View>
                  )}

                  {!qrCode && !pagamento.qrCodePix && (
                    <Text style={styles.avisoPix}>
                      O pagamento foi criado, mas o código Pix não foi retornado.
                      Consulte o status do pagamento antes de tentar novamente.
                    </Text>
                  )}

                  <View style={styles.aguardandoPagamento}>
                    <ActivityIndicator size="small" color="#10b981" />
                    <Text style={styles.textoAguardando}>
                      Aguardando o pagamento. A confirmação da reserva aparece automaticamente.
                    </Text>
                  </View>
                </>
              )}
            </View>
          )}

          {erro ? (
            <View style={styles.caixaErro}>
              <Text style={styles.textoErro}>{erro}</Text>
            </View>
          ) : null}

          {!pagamento && !confirmadaSemTaxa ? (
            <Pressable
              style={[
                styles.botaoConfirmar,
                (carregando ||
                  carregandoOrcamento ||
                  !orcamento) &&
                  styles.botaoDesabilitado,
              ]}
              onPress={confirmarReserva}
              disabled={
                carregando ||
                carregandoOrcamento ||
                !orcamento
              }
            >
              {carregando ? (
                <ActivityIndicator color="#FFFFFF" />
              ) : (
                <Text style={styles.textoBotaoConfirmar}>
                  {carregandoOrcamento
                    ? 'Calculando valores...'
                    : !orcamento
                      ? 'Orçamento indisponível'
                      : semTaxa ? 'Confirmar reserva' : (metodoPagamento === 'PIX' ? 'Confirmar reserva e gerar Pix' : 'Continuar para pagamento com cartão')}
                </Text>
              )}
            </Pressable>
          ) : (
            <Pressable
              style={styles.botaoConfirmar}
              onPress={onVoltarInicio}
            >
              <Text style={styles.textoBotaoConfirmar}>
                Ver minhas reservas
              </Text>
            </Pressable>
          )}

          {!semTaxa && <Text style={styles.rodape}>
            O pagamento da taxa não representa a quitação integral
            da locação da quadra.
          </Text>}
        </View>
      </ScrollView>
    </View>
  );
}
