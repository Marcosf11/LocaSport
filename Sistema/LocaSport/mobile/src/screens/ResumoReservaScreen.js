
import { useCallback, useEffect, useState } from 'react';

import {
  ActivityIndicator,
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
import styles from './ResumoReservaScreen.styles';
import CheckoutCartao, { nomesCartao } from './CheckoutCartao';
import { useAcompanharCartao } from '../checkoutCartao';

const INTERVALO_VERIFICACAO_MS = 5000;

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

  async function confirmarReserva() {
    if (
      carregando ||
      carregandoOrcamento ||
      pagamento ||
      !orcamento
    ) {
      return;
    }

    setCarregando(true);
    setErro('');

    try {
      let reserva = reservaCriada;

      if (!reserva) {
        reserva = await criarReserva(dadosReserva.reserva);

        if (!reserva?.id) {
          throw new Error(
            'A reserva foi enviada, mas o servidor não retornou o identificador esperado.'
          );
        }

        setReservaCriada(reserva);
      }

      if (metodoPagamento !== 'PIX') {
        const checkout = await iniciarCheckoutCartao(reserva.id, metodoPagamento);
        setPagamento(pagamentoDoCheckout(checkout));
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

      setPagamento(novoPagamento);
    } catch (falha) {
      setErro(
        falha.message ||
        'Não foi possível processar a reserva e gerar o pagamento.'
      );
    } finally {
      setCarregando(false);
    }
  }

  const statusPagamento = statusDoPagamento(pagamento);
  const pagamentoAprovado = statusPagamento === 'aprovado';
  const cartao = !!nomesCartao[pagamento?.metodoPagamento];
  const reservaConfirmada = pagamentoAprovado &&
    pagamento?.reserva?.status?.descricao?.toLowerCase() === 'confirmada';
  const reservaId = pagamento?.reserva?.id ?? reservaCriada?.id;
  const faixaHoraria = `${dadosReserva?.horarioInicial || '--:--'} às ${dadosReserva?.horarioFinal?.slice(0, 5) || '--:--'}`;
  const pagamentoEncerrado =
    statusPagamento === 'expirado' || statusPagamento === 'recusado';

  // Enquanto o Pix estiver pendente, consulta o status a cada 5 segundos.
  // Assim a reserva é confirmada mesmo que o webhook do Mercado Pago atrase.
  useEffect(() => {
    const orderId = pagamento?.mercadoPagoOrderId;

    if (!orderId || cartao || pagamentoAprovado || pagamentoEncerrado) {
      return undefined;
    }

    let ativo = true;

    const intervalo = setInterval(async () => {
      try {
        const atualizado = await verificarPagamentoPix(orderId);
        if (ativo && atualizado) {
          setPagamento((anterior) => ({ ...anterior, ...atualizado }));
        }
      } catch {
        // Falhas pontuais são ignoradas; a próxima tentativa consulta de novo.
      }
    }, INTERVALO_VERIFICACAO_MS);

    return () => {
      ativo = false;
      clearInterval(intervalo);
    };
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
                <Text style={styles.pagamentoAprovado}>✓ Taxa de reserva paga {cartao ? 'com cartão' : 'via Pix'}</Text>
                {reservaId != null && <Text style={styles.dado}>Reserva nº {reservaId}</Text>}
                <Text style={styles.nomeQuadra}>{nomeQuadra}</Text>
                <Text style={styles.nomeArena}>{nomeArena}</Text>
                <Text style={styles.endereco}>{endereco}</Text>
                <Text style={styles.dado}>{formatarData(dadosReserva?.data)}</Text>
                <Text style={styles.dado}>{faixaHoraria}</Text>
                <Text style={styles.dado}>Taxa paga: {formatarMoeda(valores?.valorTaxa)}</Text>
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
      <View style={styles.cabecalho}>
        <Pressable
          onPress={pagamento ? onVoltarInicio : onVoltar}
          style={styles.botaoVoltar}
        >
          <Text style={styles.textoVoltar}>‹ Voltar</Text>
        </Pressable>

        <Text style={styles.marca}>LocaSport</Text>
      </View>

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
          ) : !pagamento && (
            <Text style={styles.descricao}>Confira os dados da partida antes de prosseguir.</Text>
          )}

          <View style={styles.cartao}>
            <Text style={styles.tituloSecao}>Local da partida</Text>

            <Text style={styles.nomeQuadra}>{nomeQuadra}</Text>

            <Text style={styles.nomeArena}>{nomeArena}</Text>

            <Text style={styles.endereco}>{endereco}</Text>

            <View style={styles.divisor} />

            <Text style={styles.tituloSecao}>Data e horário</Text>

            <Text style={styles.dado}>
              {formatarData(dadosReserva?.data)}
            </Text>

            <Text style={styles.dado}>
              {faixaHoraria}
            </Text>

            <Text style={styles.dado}>
              {dadosReserva?.duracaoHoras}{' '}
              {dadosReserva?.duracaoHoras === 1 ? 'hora' : 'horas'}
            </Text>
          </View>

          <View style={styles.cartao}>
            <Text style={styles.tituloSecao}>Valores da reserva</Text>

            {carregandoOrcamento && !pagamento ? (
              <View>
                <ActivityIndicator color="#2563EB" />
                <Text style={styles.observacao}>
                  Calculando os valores da reserva...
                </Text>
              </View>
            ) : (
              <>
                <View style={styles.linhaValor}>
                  <Text style={styles.rotuloValor}>
                    Valor total da locação
                  </Text>

                  <Text style={styles.valor}>
                    {formatarMoeda(valores?.valorTotal)}
                  </Text>
                </View>

                <View style={styles.linhaValor}>
                  <Text style={styles.rotuloValor}>
                    {pagamentoAprovado ? 'Taxa de reserva paga' : 'Taxa de reserva'}
                  </Text>

                  <Text style={styles.valorDestaque}>
                    {formatarMoeda(valores?.valorTaxa)}
                  </Text>
                </View>

                <View style={styles.linhaValor}>
                  <Text style={styles.rotuloValor}>
                    Restante a pagar na arena
                  </Text>

                  <Text style={styles.valor}>
                    {formatarMoeda(valores?.valorRestante)}
                  </Text>
                </View>

                {valores?.percentualTaxa !== null &&
                  valores?.percentualTaxa !== undefined && (
                    <Text style={styles.percentual}>
                      Taxa aplicada: {valores.percentualTaxa}%
                    </Text>
                  )}
              </>
            )}

            <Text style={styles.observacao}>
              Somente a taxa de reserva será paga pelo aplicativo.
              O restante será pago diretamente à arena.
            </Text>
          </View>

          {!pagamento ? (
            <View style={styles.cartao}>
              <Text style={styles.tituloSecao}>
                Forma de pagamento
              </Text>

              {Object.entries({ PIX: 'Pix', ...nomesCartao }).map(([metodo, nome]) => (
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
                onTentarNovamente={() => { setPagamento(null); setErro(''); }} />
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

                  {!!qrCode && (
                    <Image source={{ uri: qrCode }} style={styles.qrCode} resizeMode="contain" />
                  )}

                  {!!pagamento.qrCodePix && (
                    <View style={styles.codigoPixContainer}>
                      <Text style={styles.rotuloCodigoPix}>Código Pix</Text>
                      <Text selectable style={styles.codigoPix}>{pagamento.qrCodePix}</Text>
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

          {!pagamento ? (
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
                      : (metodoPagamento === 'PIX' ? 'Confirmar reserva e gerar Pix' : 'Continuar para pagamento com cartão')}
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

          <Text style={styles.rodape}>
            O pagamento da taxa não representa a quitação integral
            da locação da quadra.
          </Text>
        </View>
      </ScrollView>
    </View>
  );
}
