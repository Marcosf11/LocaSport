
package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.config.HorarioLocaSport;
import com.locasport.LocaSport.dto.CheckoutCartaoResponse;

import com.locasport.LocaSport.model.*;
import com.locasport.LocaSport.repository.*;

import jakarta.transaction.Transactional;

import java.net.URI;
import java.time.Duration;
import java.util.Set;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PagamentoService {
        @org.springframework.beans.factory.annotation.Autowired
        private CancelamentoService cancelamentos;

        @org.springframework.beans.factory.annotation.Autowired
        private TransactionTemplate transacao;

        private final PagamentoRepository pagamentoRepository;
        private final LogPagamentoRepository logPagamentoRepository;
        private final PagamentoStatusRepository pagamentoStatusRepository;
        private final ReservaRepository reservaRepository;
        private final ReservaStatusRepository reservaStatusRepository;
        private final LogReservaRepository logReservaRepository;
        private final MercadoPagoService mercadoPagoService;

        public PagamentoService(
                PagamentoRepository pagamentoRepository,
                LogPagamentoRepository logPagamentoRepository,
                PagamentoStatusRepository pagamentoStatusRepository,
                ReservaRepository reservaRepository,
                ReservaStatusRepository reservaStatusRepository,
                LogReservaRepository logReservaRepository,
                MercadoPagoService mercadoPagoService) {

                this.pagamentoRepository = pagamentoRepository;
                this.logPagamentoRepository = logPagamentoRepository;
                this.pagamentoStatusRepository = pagamentoStatusRepository;
                this.reservaRepository = reservaRepository;
                this.reservaStatusRepository = reservaStatusRepository;
                this.logReservaRepository = logReservaRepository;
                this.mercadoPagoService = mercadoPagoService;
        }

        @Transactional
        public Pagamento salvar(Pagamento pagamento, Usuario usuario) {

                if (pagamento == null || pagamento.getReserva() == null
                        || pagamento.getReserva().getId() == null) {
                        throw new IllegalArgumentException(
                                "Informe uma reserva já cadastrada.");
                }

                LocalDateTime agoraUtc = HorarioLocaSport.agoraUtc();
                Reserva reserva = buscarReservaPendente(pagamento.getReserva().getId(), usuario, agoraUtc);

                boolean pagamentoPendente =
                        pagamentoRepository.existsByReserva_IdAndStatus_DescricaoIgnoreCase(
                                reserva.getId(), "Pendente");

                boolean pagamentoAprovado =
                        pagamentoRepository.existsByReserva_IdAndStatus_DescricaoIgnoreCase(
                                reserva.getId(), "Aprovado");

                if (pagamentoPendente) {
                        throw new IllegalArgumentException(
                                "Esta reserva já possui um pagamento pendente.");
                }

                if (pagamentoAprovado) {
                        throw new IllegalArgumentException(
                                "Esta reserva já possui um pagamento aprovado.");
                }

                String metodo = pagamento.getMetodoPagamento();

                if (metodo == null || !metodo.trim().equalsIgnoreCase("PIX")) {
                        throw new IllegalArgumentException(
                                "No momento, somente Pix está integrado.");
                }

                Pagamento salvo = prepararPagamento(reserva, usuario, "PIX", agoraUtc);
                BigDecimal valorTaxa = salvo.getValorTaxa();
                Usuario pagador = reserva.getUsuario();

                String chaveIdempotencia = "locasport-pagamento-" + salvo.getId();

                Map<?, ?> resposta;
                try {
                        resposta = mercadoPagoService.criarOrderPix(
                                salvo.getId(), valorTaxa, pagador.getEmail(), chaveIdempotencia);
                        return concluirPix(salvo, usuario, resposta);
                } catch (RestClientException | IllegalStateException erro) {
                        var detalhes = RegistroLog.pagamento(salvo);
                        detalhes.remove("pagamentoId");
                        detalhes.put("tentativaPagamentoId", salvo.getId());
                        var autor = RegistroLog.autor(usuario);
                        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                                @Override
                                public void afterCompletion(int status) {
                                        if (status == STATUS_ROLLED_BACK) {
                                                registrarFalhaIntegracao("PixGeracaoFalhou", "Falha ao gerar Pix.",
                                                        usuario, autor, null, null, erro, detalhes);
                                        }
                                }
                        });
                        throw erro;
                }
        }

        private Pagamento concluirPix(Pagamento salvo, Usuario usuario, Map<?, ?> resposta) {
                if (resposta == null || resposta.get("id") == null) {
                        throw new IllegalStateException(
                                "O Mercado Pago não retornou o ID da Order.");
                }

                salvo.setMercadoPagoOrderId(resposta.get("id").toString());

                Object transactionsObj = resposta.get("transactions");

                if (!(transactionsObj instanceof Map<?, ?> transactions)) {
                        throw new IllegalStateException(
                                "O Mercado Pago não retornou os dados da transação Pix.");
                }

                Object paymentsObj = transactions.get("payments");

                if (!(paymentsObj instanceof List<?> payments)
                        || payments.isEmpty()
                        || !(payments.get(0) instanceof Map<?, ?> primeiroPagamento)) {
                        throw new IllegalStateException(
                                "O Mercado Pago não retornou os dados do pagamento Pix.");
                }

                Object paymentId = primeiroPagamento.get("id");

                if (paymentId == null) {
                        throw new IllegalStateException(
                                "O Mercado Pago não retornou o ID do pagamento Pix.");
                }

                Object methodObj = primeiroPagamento.get("payment_method");

                if (!(methodObj instanceof Map<?, ?> paymentMethod)) {
                        throw new IllegalStateException(
                                "O Mercado Pago não retornou os dados do método Pix.");
                }

                Object qrCode = paymentMethod.get("qr_code");

                if (qrCode == null || qrCode.toString().isBlank()) {
                        throw new IllegalStateException(
                                "O Mercado Pago não retornou o código Pix para pagamento.");
                }

                salvo.setMercadoPagoPaymentId(paymentId.toString());
                salvo.setQrCodePix(qrCode.toString());

                Object qrBase64 = paymentMethod.get("qr_code_base64");

                if (qrBase64 != null && !qrBase64.toString().isBlank()) {
                        salvo.setQrCodeBase64(qrBase64.toString());
                }

                Object expiracao = primeiroPagamento.get("date_of_expiration");

                if (expiracao != null) {
                        try {
                                salvo.setDataExpiracao(
                                        HorarioLocaSport.emUtc(OffsetDateTime.parse(expiracao.toString()).toInstant()));
                        } catch (DateTimeParseException e) {
                                throw new IllegalStateException(
                                        "O Mercado Pago retornou uma data de expiração inválida.", e);
                        }
                }

                Pagamento atualizado = pagamentoRepository.save(salvo);
                logPagamentoRepository.save(RegistroLog.logPagamento(atualizado, usuario, RegistroLog.autor(usuario),
                        "PixGerado", "Pix gerado e associado ao pagamento da reserva.", RegistroLog.status(atualizado),
                        "Sucesso", RegistroLog.dados()));
                return atualizado;
        }

        public CheckoutCartaoResponse iniciarCartao(Long reservaId, MetodoCartao metodo, Usuario usuario) {
                if (reservaId == null || metodo == null) {
                        throw new IllegalArgumentException("Informe a reserva e o tipo de cartão.");
                }
                if (metodo != MetodoCartao.CARTAO_CREDITO) {
                        throw new IllegalArgumentException("O checkout aceita apenas cartão de crédito.");
                }

                Long pagamentoId = transacao.execute(status -> prepararCheckoutCartao(reservaId, metodo, usuario));
                try {
                        return transacao.execute(status -> criarCheckoutCartao(reservaId, pagamentoId, usuario));
                } catch (RestClientException erro) {
                        registrarFalhaIntegracao("CheckoutCartaoFalhou", "Falha ao disponibilizar o checkout de cartão.",
                                usuario, RegistroLog.autor(usuario), pagamentoId, null, erro, RegistroLog.dados());
                        throw erro;
                }
        }

        private Long prepararCheckoutCartao(Long reservaId, MetodoCartao metodo, Usuario usuario) {
                LocalDateTime agoraUtc = HorarioLocaSport.agoraUtc();
                Reserva reserva = buscarReservaPendente(reservaId, usuario, agoraUtc);
                if (reserva.getData() == null || reserva.getHora_Inicio() == null) {
                        throw new IllegalArgumentException("A reserva precisa ter data e horário de início.");
                }
                LocalDateTime inicioUtc = HorarioLocaSport.emUtc(LocalDateTime.of(reserva.getData(), reserva.getHora_Inicio())
                        .atZone(HorarioLocaSport.FUSO_ARENAS).toInstant());
                LocalDateTime prazo = reserva.getDataExpiracao();
                if (prazo == null || inicioUtc.isBefore(prazo)) prazo = inicioUtc;
                if (!prazo.isAfter(agoraUtc.plusSeconds(10))) {
                        throw new IllegalArgumentException("O prazo para pagar esta reserva terminou ou está prestes a terminar.");
                }

                var existente = pagamentoRepository.findFirstByReserva_IdAndStatus_DescricaoIgnoreCaseOrderByIdDesc(
                        reservaId, "Pendente");
                if (existente.isPresent()) {
                        Pagamento anterior = existente.get();
                        if (!metodo.name().equals(anterior.getMetodoPagamento())) {
                                throw new IllegalArgumentException("Esta reserva já possui outro pagamento pendente.");
                        }
                        return anterior.getId();
                }
                if (pagamentoRepository.existsByReserva_IdAndStatus_DescricaoIgnoreCase(reservaId, "Aprovado")) {
                        throw new IllegalArgumentException("Esta reserva já possui um pagamento aprovado.");
                }
                mercadoPagoService.validarConfiguracaoCartao();
                Pagamento pagamento = prepararPagamento(reserva, usuario, metodo.name(), agoraUtc.withNano(0));
                pagamento.setMercadoPagoCheckoutPro(true);
                pagamento.setDataExpiracao(prazo.withNano(0));
                return pagamento.getId();
        }

        private CheckoutCartaoResponse criarCheckoutCartao(Long reservaId, Long pagamentoId, Usuario usuario) {
                LocalDateTime agoraUtc = HorarioLocaSport.agoraUtc();
                buscarReservaPendente(reservaId, usuario, agoraUtc);
                Pagamento pagamento = pagamentoRepository.bloquearPorId(pagamentoId).orElseThrow();
                if (!"Pendente".equalsIgnoreCase(pagamento.getStatus().getDescricao())
                        || pagamento.getDataExpiracao() == null
                        || !pagamento.getDataExpiracao().isAfter(agoraUtc)) {
                        throw new IllegalArgumentException("O prazo para pagar esta reserva terminou.");
                }
                if (!pagamento.isMercadoPagoCheckoutPro() || pagamento.getMercadoPagoOrderId() != null) {
                        return respostaCartao(pagamento, agoraUtc);
                }
                if (!pagamento.getDataExpiracao().isAfter(agoraUtc.plusSeconds(10))) {
                        throw new IllegalArgumentException("O prazo para pagar esta reserva terminou.");
                }

                // A referência, a chave e o corpo ficam estáveis mesmo se o processo cair após o POST.
                Duration duracao = Duration.between(pagamento.getDataCriacao(), pagamento.getDataExpiracao());
                Map<?, ?> order = mercadoPagoService.criarOrderCartao(
                        pagamento.getId(), pagamento.getValorTaxa(), duracao);
                String orderId = texto(order, "id");
                String url;
                try {
                        url = validarCheckoutCartao(texto(order, "checkout_url"));
                } catch (IllegalStateException erro) {
                        throw new RestClientException("Endereço de checkout inválido.");
                }
                if (orderId.isBlank() || !"created".equals(texto(order, "status"))) {
                        throw new RestClientException("O Mercado Pago não retornou um checkout de cartão ativo.");
                }
                pagamento.setMercadoPagoOrderId(orderId);
                pagamento.setCheckoutCartaoUrl(url);
                Pagamento atualizado = pagamentoRepository.save(pagamento);
                logPagamentoRepository.save(RegistroLog.logPagamento(atualizado, usuario, RegistroLog.autor(usuario),
                        "CheckoutCartaoDisponibilizado", "Checkout de cartão de crédito disponibilizado.",
                        RegistroLog.status(atualizado), "Sucesso", RegistroLog.dados()));
                return respostaCartao(atualizado, HorarioLocaSport.agoraUtc());
        }

        @Transactional
        public CheckoutCartaoResponse consultarCartao(Long reservaId, Usuario usuario) {
                validarUsuario(usuario);
                Pagamento pagamento = pagamentoRepository
                        .findFirstByReserva_IdAndReserva_Usuario_IdAndMetodoPagamentoInOrderByIdDesc(
                                reservaId, usuario.getId(), List.of(MetodoCartao.CARTAO_CREDITO.name(),
                                        MetodoCartao.CARTAO_DEBITO.name()))
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pagamento de cartão não encontrado."));
                return respostaCartao(pagamento, HorarioLocaSport.agoraUtc());
        }

        private static CheckoutCartaoResponse respostaCartao(Pagamento pagamento, LocalDateTime agora) {
                boolean ativo = "Pendente".equals(pagamento.getStatus().getDescricao())
                        && "Pendente".equals(pagamento.getReserva().getStatus().getDescricao())
                        && pagamento.getDataExpiracao() != null && pagamento.getDataExpiracao().isAfter(agora);
                String url = ativo ? pagamento.getCheckoutCartaoUrl() : null;
                return CheckoutCartaoResponse.de(pagamento, url == null ? null : validarCheckoutCartao(url));
        }

        static String validarCheckoutCartao(String url) {
                URI uri;
                try {
                        uri = URI.create(url);
                } catch (IllegalArgumentException erro) {
                        throw new IllegalStateException("Endereço de checkout inválido.");
                }
                var dominios = Set.of("mercadopago.com.br", "www.mercadopago.com.br", "sandbox.mercadopago.com.br");
                if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || !dominios.contains(uri.getHost())
                        || uri.getRawUserInfo() != null || (uri.getPort() != -1 && uri.getPort() != 443)
                        || uri.getPath() == null || !uri.getPath().startsWith("/checkout/")) {
                        throw new IllegalStateException("Endereço de checkout inválido.");
                }
                return url;
        }

        private static String texto(Map<?, ?> objeto, String chave) {
                Object valor = objeto == null ? null : objeto.get(chave);
                return valor == null ? "" : valor.toString();
        }

        private Reserva buscarReservaPendente(Long reservaId, Usuario usuario, LocalDateTime agoraUtc) {
                validarUsuario(usuario);

                Reserva reserva = reservaRepository.buscarPorIdComBloqueio(
                                reservaId)
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND, "Reserva não encontrada."));

                validarProprietarioReserva(reserva, usuario);

                if (reserva.getStatus() == null
                        || !"Pendente".equalsIgnoreCase(
                        reserva.getStatus().getDescricao())) {
                        throw new IllegalArgumentException(
                                "Só é possível pagar uma reserva pendente.");
                }

                if (reserva.getDataExpiracao() != null && !reserva.getDataExpiracao().isAfter(agoraUtc)) {
                        throw new IllegalArgumentException("O prazo para pagar esta reserva terminou.");
                }

                return reserva;
        }

        private Pagamento prepararPagamento(Reserva reserva, Usuario usuario, String metodo, LocalDateTime agoraUtc) {
                if (reserva.getValor() == null
                        || reserva.getValor().compareTo(BigDecimal.ZERO) <= 0) {
                        throw new IllegalArgumentException(
                                "A reserva precisa possuir um valor válido.");
                }

                if (reserva.getQuadra() == null
                        || reserva.getQuadra().getArena() == null) {
                        throw new IllegalArgumentException(
                                "A reserva precisa estar vinculada a uma arena.");
                }

                BigDecimal percentualTaxa = obterPercentualTaxaReserva(reserva);

                if (percentualTaxa == null
                        || percentualTaxa.compareTo(BigDecimal.ZERO) < 0
                        || percentualTaxa.compareTo(new BigDecimal("100")) > 0) {
                        throw new IllegalArgumentException(
                                "O percentual deve estar entre 0 e 100.");
                }

                if (percentualTaxa.compareTo(BigDecimal.ZERO) == 0) {
                        throw new IllegalArgumentException(
                                "A taxa é 0%. A reserva deve seguir o fluxo sem pagamento antecipado.");
                }

                Usuario pagador = reserva.getUsuario();

                if (pagador == null || pagador.getEmail() == null
                        || pagador.getEmail().isBlank()) {
                        throw new IllegalArgumentException(
                                "O usuário da reserva precisa possuir um e-mail cadastrado.");
                }

                BigDecimal valorTotal = reserva.getValor()
                        .setScale(2, RoundingMode.HALF_UP);

                BigDecimal valorTaxa = valorTotal.multiply(percentualTaxa)
                        .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);

                if (valorTaxa.compareTo(BigDecimal.ZERO) <= 0) {
                        throw new IllegalArgumentException(
                                "O valor da taxa precisa ser maior que zero para iniciar o pagamento.");
                }

                BigDecimal valorRestante = valorTotal.subtract(valorTaxa)
                        .setScale(2, RoundingMode.HALF_UP);

                Pagamento pagamento = new Pagamento();
                pagamento.setReserva(reserva);
                pagamento.setValorTotal(valorTotal);
                pagamento.setPercentualTaxa(percentualTaxa);
                pagamento.setValorTaxa(valorTaxa);
                pagamento.setValorRestante(valorRestante);
                pagamento.setMetodoPagamento(metodo);
                pagamento.setDataCriacao(agoraUtc);
                pagamento.setStatus(buscarStatusPagamento("Pendente"));

                Pagamento salvo = pagamentoRepository.saveAndFlush(pagamento);
                registrarLog(salvo, usuario, "Criacao");

                return salvo;
        }

        @Transactional
        public Pagamento simularResultado(
                Long pagamentoId, Usuario usuario, boolean aprovado) {

                validarUsuario(usuario);

                Pagamento pagamento = pagamentoRepository.findById(pagamentoId)
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND, "Pagamento não encontrado."));

                if (MetodoCartao.corresponde(pagamento.getMetodoPagamento())) {
                        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Pagamentos de cartão só podem ser confirmados pelo Mercado Pago.");
                }

                Reserva reserva = reservaRepository.buscarPorIdComBloqueio(
                                pagamento.getReserva().getId())
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND, "Reserva não encontrada."));

                validarProprietarioReserva(reserva, usuario);

                if (reserva.getStatus() == null
                        || !"Pendente".equalsIgnoreCase(
                        reserva.getStatus().getDescricao())) {
                        throw new IllegalArgumentException(
                                "Só é possível processar pagamentos de reservas pendentes.");
                }

                if (pagamento.getStatus() == null
                        || !"Pendente".equalsIgnoreCase(
                        pagamento.getStatus().getDescricao())) {
                        throw new IllegalArgumentException(
                                "Somente pagamentos pendentes podem ser processados.");
                }

                pagamento.setStatus(buscarStatusPagamento(
                        aprovado ? "Aprovado" : "Recusado"));

                if (aprovado) {
                        pagamento.setAprovacaoSimulada(true);
                        pagamento.setDataConfirmacao(HorarioLocaSport.agoraUtc());

                        ReservaStatus confirmada = reservaStatusRepository
                                .findByDescricaoIgnoreCase("Confirmada")
                                .orElseThrow(() -> new IllegalStateException(
                                        "Status de reserva Confirmada não cadastrado."));

                        String anterior = RegistroLog.status(reserva);
                        reserva.setStatus(confirmada);
                        reservaRepository.save(reserva);
                        registrarConfirmacaoReserva(reserva, pagamento, usuario, RegistroLog.autor(usuario), anterior,
                                "Reserva confirmada após aprovação simulada do pagamento.");
                }

                Pagamento atualizado = pagamentoRepository.save(pagamento);

                logPagamentoRepository.save(RegistroLog.logPagamento(atualizado, usuario, RegistroLog.autor(usuario),
                        aprovado ? "PagamentoAprovado" : "PagamentoRecusado",
                        aprovado ? "Aprovação simulada do pagamento." : "Recusa simulada do pagamento.",
                        "Pendente", aprovado ? "Sucesso" : "Recusado", RegistroLog.dados("simulacao", true)));

                return atualizado;
        }

        /**
         * Consulta a Order na API antes de processar a confirmação.
         * O controller só deve chamar este método após validar a assinatura
         * da notificação recebida.
         */
        @Transactional
        public Pagamento processarOrderMercadoPago(String orderId) {
                return processarOrderMercadoPago(orderId, null);
        }

        @Transactional
        public Pagamento processarOrderMercadoPago(String orderId, Boolean origemWebhookCheckoutPro) {
                return processarOrderMercadoPago(orderId, origemWebhookCheckoutPro, null);
        }

        @Transactional
        public Pagamento processarOrderMercadoPago(String orderId, Boolean origemWebhookCheckoutPro, Usuario responsavel) {
                var autor = responsavel == null
                        ? RegistroLog.sistema(origemWebhookCheckoutPro == null ? RegistroLog.SISTEMA : RegistroLog.WEBHOOK)
                        : RegistroLog.autor(responsavel);

                if (orderId == null || orderId.isBlank()) {
                        throw new IllegalArgumentException(
                                "O ID do pedido do Mercado Pago é obrigatório.");
                }

                Long reservaId = pagamentoRepository.buscarReservaPorOrder(orderId)
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pagamento não encontrado."));
                Reserva reserva = reservaRepository.buscarPorIdComBloqueio(reservaId)
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reserva não encontrada."));
                Pagamento pagamento = pagamentoRepository.bloquearPorOrder(orderId)
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pagamento não encontrado."));

                boolean checkoutPro = pagamento.isMercadoPagoCheckoutPro();
                if (origemWebhookCheckoutPro != null && origemWebhookCheckoutPro != checkoutPro) {
                        throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Pagamento não encontrado nesta aplicação.");
                }

                Map<?, ?> order = checkoutPro ? mercadoPagoService.consultarOrder(orderId, true)
                        : mercadoPagoService.consultarOrder(orderId);
                if (!orderId.equals(texto(order, "id"))) {
                        throw new IllegalStateException("A Order consultada não corresponde ao pedido recebido.");
                }

                String referenciaEsperada = "locasport-pagamento-" + pagamento.getId();

                if (!referenciaEsperada.equals(
                        String.valueOf(order.get("external_reference")))) {
                        throw new IllegalStateException(
                                "A referência externa da Order não corresponde ao pagamento.");
                }

                BigDecimal totalOrder;

                try {
                        totalOrder = new BigDecimal(
                                String.valueOf(order.get("total_amount")));
                } catch (NumberFormatException | NullPointerException e) {
                        throw new IllegalStateException(
                                "O Mercado Pago retornou um valor total inválido.", e);
                }

                if (pagamento.getValorTaxa() == null
                        || totalOrder.compareTo(pagamento.getValorTaxa()) != 0) {
                        throw new IllegalStateException(
                                "O valor da Order não corresponde à taxa do pagamento.");
                }

                String status = String.valueOf(order.get("status"));
                String detalhe = String.valueOf(order.get("status_detail"));

                boolean cartao = MetodoCartao.corresponde(pagamento.getMetodoPagamento());
                if (!"processed".equalsIgnoreCase(status) || !"accredited".equalsIgnoreCase(detalhe)) {
                        if (cartao && Set.of("failed", "canceled", "expired").contains(status)) {
                                encerrarCheckoutCartao(pagamento, "failed".equals(status) ? "Recusado" : "Expirado",
                                        responsavel, autor, status);
                        }
                        return pagamento;
                }

                if (cartao) validarCartaoAprovado(order, pagamento);
                BigDecimal valorPago = null;
                try {
                        String recebido = texto(order, "total_paid_amount");
                        if (!recebido.isBlank()) valorPago = new BigDecimal(recebido);
                } catch (NumberFormatException ignorado) {
                        // O campo opcional de auditoria não altera o processamento da aprovação.
                }
                confirmarPagamentoMercadoPago(pagamento, reserva, responsavel, autor, valorPago);
                return pagamento;
        }

        private void validarCartaoAprovado(Map<?, ?> order, Pagamento pagamento) {
                String tipo = MetodoCartao.valueOf(pagamento.getMetodoPagamento()).getTipoMercadoPago();
                boolean checkoutPro = pagamento.isMercadoPagoCheckoutPro();
                String id = validarTransacaoCartao(order, pagamento.getValorTaxa(), tipo, checkoutPro);
                if (!"Aprovado".equalsIgnoreCase(pagamento.getStatus().getDescricao())) {
                        pagamento.setMercadoPagoPaymentId(id);
                }
        }

        static String validarTransacaoCartao(Map<?, ?> order, BigDecimal taxa, String tipo, boolean checkoutPro) {
                String moeda = texto(order, "currency");
                if (moeda.isBlank()) moeda = texto(order, "currency_id");
                if (((checkoutPro || !moeda.isBlank()) && !"BRL".equals(moeda))
                        || !valorIgual(texto(order, "total_paid_amount"), taxa)
                        || !(order.get("transactions") instanceof Map<?, ?> transacoes)
                        || !(transacoes.get("payments") instanceof List<?> pagamentos)) {
                        throw new IllegalStateException("A Order de cartão não corresponde à taxa de reserva.");
                }

                List<Map<?, ?>> creditados = new java.util.ArrayList<>();
                for (Object item : pagamentos) {
                        if (item instanceof Map<?, ?> transacao && "processed".equals(texto(transacao, "status"))
                                && "accredited".equals(texto(transacao, "status_detail"))) {
                                creditados.add(transacao);
                        }
                }
                if (creditados.size() != 1) {
                        throw new IllegalStateException("A Order deve ter um único pagamento de cartão creditado.");
                }

                Map<?, ?> transacao = creditados.getFirst();
                String id = texto(transacao, "id");
                if (id.isBlank() || !(transacao.get("payment_method") instanceof Map<?, ?> meio)
                        || !tipo.equals(texto(meio, "type"))
                        || !valorIgual(texto(transacao, "amount"), taxa)
                        || (checkoutPro && (!"1".equals(texto(meio, "installments"))
                                || !valorIgual(texto(transacao, "paid_amount"), taxa)))) {
                        throw new IllegalStateException("O pagamento creditado não corresponde ao cartão ou valor esperado.");
                }
                return id;
        }

        private static boolean valorIgual(String valor, BigDecimal esperado) {
                try {
                        return new BigDecimal(valor).compareTo(esperado) == 0;
                } catch (NumberFormatException erro) {
                        return false;
                }
        }

        private void encerrarCheckoutCartao(Pagamento pagamento, String status) {
                encerrarCheckoutCartao(pagamento, status, null, RegistroLog.sistema(RegistroLog.SISTEMA), null);
        }

        private void encerrarCheckoutCartao(Pagamento pagamento, String status, Usuario responsavel,
                        RegistroLog.Autor autor, String statusExterno) {
                if (!"Pendente".equalsIgnoreCase(pagamento.getStatus().getDescricao())) return;
                pagamento.setStatus(buscarStatusPagamento(status));
                pagamentoRepository.save(pagamento);
                String descricao = "canceled".equals(statusExterno) ? "Cobrança de cartão cancelada no Mercado Pago."
                        : "Recusado".equals(status) ? "Pagamento com cartão recusado." : "Checkout de cartão expirado.";
                logPagamentoRepository.save(RegistroLog.logPagamento(pagamento, responsavel, autor,
                        "PagamentoCartao" + status, descricao, "Pendente",
                        "Recusado".equals(status) ? "Recusado" : "Sucesso",
                        RegistroLog.dados("statusExterno", statusExterno)));
        }

        public Pagamento encerrarCartaoAntesDeCancelarReserva(Long reservaId) {
                var pendente = pagamentoRepository.findFirstByReserva_IdAndStatus_DescricaoIgnoreCaseOrderByIdDesc(
                        reservaId, "Pendente");
                if (pendente.isEmpty() || !MetodoCartao.corresponde(pendente.get().getMetodoPagamento())) return null;

                Pagamento cartao = pendente.get();
                String orderId = cartao.getMercadoPagoOrderId();
                if (orderId == null && cartao.isMercadoPagoCheckoutPro()) {
                        encerrarCheckoutCartao(cartao, "Expirado");
                        return cartao;
                }
                Map<?, ?> order = mercadoPagoService.cancelarOrderCartao(orderId, cartao.isMercadoPagoCheckoutPro());
                String status = texto(order, "status");
                if (!orderId.equals(texto(order, "id"))) {
                        throw new IllegalStateException("A resposta não corresponde ao checkout de cartão.");
                }
                if (Set.of("canceled", "failed", "expired").contains(status)) {
                        encerrarCheckoutCartao(cartao, "failed".equals(status) ? "Recusado" : "Expirado");
                        return cartao;
                }
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Aguarde a confirmação do pagamento de cartão antes de cancelar a reserva.");
        }

        private void confirmarPagamentoMercadoPago(Pagamento pagamento, Reserva reserva, Usuario responsavel,
                        RegistroLog.Autor autor, BigDecimal valorPago) {

                String statusPagamento = pagamento.getStatus() == null
                        ? ""
                        : pagamento.getStatus().getDescricao();

                if (("Aprovado".equalsIgnoreCase(statusPagamento) && !pagamento.isAprovacaoSimulada())
                        || pagamento.getDataEstorno() != null) {
                        return;
                }

                boolean pagamentoPendente =
                        "Pendente".equalsIgnoreCase(statusPagamento);

                boolean pagamentoExpirado =
                        "Expirado".equalsIgnoreCase(statusPagamento);

                if (!pagamentoPendente && !pagamentoExpirado && !pagamento.isAprovacaoSimulada()
                        && (reserva.getStatus() == null || !"Cancelada".equalsIgnoreCase(reserva.getStatus().getDescricao()))) {
                        throw new IllegalStateException(
                                "O pagamento não está pendente nem expirado e não pode ser confirmado.");
                }

                LocalDateTime agora = HorarioLocaSport.agoraUtc();

                String statusReserva = reserva.getStatus() == null
                        ? ""
                        : reserva.getStatus().getDescricao();

                boolean reservaPendente =
                        "Pendente".equalsIgnoreCase(statusReserva);

                boolean reservaConfirmada =
                        "Confirmada".equalsIgnoreCase(statusReserva);

                boolean reservaExpirada = reserva.getDataExpiracao() != null
                        && !reserva.getDataExpiracao().isAfter(agora);
                boolean cartao = MetodoCartao.corresponde(pagamento.getMetodoPagamento());
                boolean checkoutExpirado = cartao && pagamento.getDataExpiracao() != null
                        && !pagamento.getDataExpiracao().isAfter(agora);

                PagamentoStatus aprovado = pagamentoStatusRepository
                        .findByDescricaoIgnoreCase("Aprovado")
                        .orElseThrow(() -> new IllegalStateException(
                                "Status de pagamento Aprovado não cadastrado."));

                pagamento.setStatus(aprovado);
                pagamento.setAprovacaoSimulada(false);
                pagamento.setDataConfirmacao(agora);

                String acaoLog;

                if (reservaPendente && !reservaExpirada && !checkoutExpirado) {

                        ReservaStatus confirmada = reservaStatusRepository
                                .findByDescricaoIgnoreCase("Confirmada")
                                .orElseThrow(() -> new IllegalStateException(
                                        "Status de reserva Confirmada não cadastrado."));

                        reserva.setStatus(confirmada);
                        if (MetodoCartao.corresponde(pagamento.getMetodoPagamento())) reserva.setStatus_Pagamento(true);
                        reservaRepository.save(reserva);

                        registrarConfirmacaoReserva(reserva, pagamento, responsavel, autor, statusReserva,
                                "Reserva confirmada após aprovação do pagamento pelo Mercado Pago.");
                        acaoLog = "PagamentoAprovadoMercadoPago";

                } else if (reservaConfirmada && !checkoutExpirado) {

                        acaoLog = "PagamentoAprovadoMercadoPago";

                } else {

                        acaoLog = "PagamentoAprovadoMercadoPagoReservaCanceladaOuExpirada";
                        if ("Cancelada".equalsIgnoreCase(statusReserva)
                                || (cartao && (reservaExpirada || checkoutExpirado || "Expirada".equalsIgnoreCase(statusReserva)))) {
                                cancelamentos.solicitarEstorno(pagamento,
                                        RegistroLog.WEBHOOK.equals(autor.origem()) ? RegistroLog.WEBHOOK : RegistroLog.SISTEMA,
                                        "PAGAMENTO_APROVADO_APOS_CANCELAMENTO_OU_EXPIRACAO");
                        }
                }

                pagamentoRepository.save(pagamento);

                logPagamentoRepository.save(RegistroLog.logPagamento(pagamento, responsavel, autor, acaoLog,
                        "Pagamento aprovado pelo Mercado Pago.", statusPagamento, "Sucesso",
                        RegistroLog.dados("valorPago", valorPago, "statusReserva", RegistroLog.status(reserva))));

        }

        @Transactional
        public Reserva confirmarReservaSemTaxa(
                Long reservaId, Usuario usuario) {

                validarUsuario(usuario);

                Reserva reserva = reservaRepository
                        .buscarPorIdComBloqueio(reservaId)
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Reserva não encontrada."));

                validarProprietarioReserva(reserva, usuario);

                if (reserva.getStatus() == null
                        || !"Pendente".equalsIgnoreCase(
                        reserva.getStatus().getDescricao())) {
                        throw new IllegalArgumentException(
                                "Somente reservas pendentes podem ser confirmadas.");
                }

                if (reserva.getData() == null
                        || reserva.getHora_Inicio() == null) {
                        throw new IllegalArgumentException(
                                "A reserva precisa ter data e horário de início.");
                }

                LocalDateTime inicioReserva = LocalDateTime.of(
                        reserva.getData(),
                        reserva.getHora_Inicio());

                if (!inicioReserva.isAfter(HorarioLocaSport.agoraLocal())) {
                        throw new IllegalArgumentException(
                                "Não é possível confirmar uma reserva cujo horário já começou.");
                }

                if (reserva.getQuadra() == null
                        || reserva.getQuadra().getArena() == null) {
                        throw new IllegalArgumentException(
                                "A reserva precisa estar vinculada a uma arena.");
                }

                BigDecimal percentualTaxa = obterPercentualTaxaReserva(reserva);

                if (percentualTaxa == null
                        || percentualTaxa.compareTo(BigDecimal.ZERO) != 0) {
                        throw new IllegalArgumentException(
                                "Este fluxo só pode ser usado quando a taxa é 0%.");
                }

                if (pagamentoRepository.existsByReserva_Id(reservaId)) {
                        throw new IllegalStateException(
                                "Já existe um pagamento associado a esta reserva.");
                }

                ReservaStatus confirmada = reservaStatusRepository
                        .findByDescricaoIgnoreCase("Confirmada")
                        .orElseThrow(() -> new IllegalStateException(
                                "Status de reserva Confirmada não cadastrado."));

                reserva.setStatus(confirmada);

                Reserva reservaSalva = reservaRepository.save(reserva);

                LogReserva log = new LogReserva();
                log.setAcao("ConfirmacaoSemTaxa");
                log.setData_hora(HorarioLocaSport.agoraUtc());
                log.setUsuario(usuario);
                log.setReserva(reservaSalva);

                var detalhes = RegistroLog.reserva(reservaSalva);
                detalhes.putAll(RegistroLog.dados("percentualTaxa", percentualTaxa,
                        "valorCobrado", BigDecimal.ZERO, "valorRestante", reservaSalva.getValor()));
                RegistroLog.preencher(log, RegistroLog.autor(usuario), "Reserva confirmada sem taxa de reserva.",
                        "Pendente", RegistroLog.status(reservaSalva), "Sucesso", detalhes);
                logReservaRepository.save(log);

                return reservaSalva;
        }

        private BigDecimal obterPercentualTaxaReserva(Reserva reserva) {

                if (reserva == null || reserva.getQuadra() == null
                        || reserva.getQuadra().getArena() == null) {
                        throw new IllegalArgumentException(
                                "A reserva precisa estar vinculada a uma quadra e a uma arena.");
                }

                if (reserva.getPercentualTaxaRegistrado() != null) return reserva.getPercentualTaxaRegistrado();

                BigDecimal percentualQuadra =
                        reserva.getQuadra().getPercentualTaxaReserva();

                if (percentualQuadra != null) {
                        return percentualQuadra;
                }

                return reserva.getQuadra()
                        .getArena()
                        .getPercentualTaxaReserva();
        }

        private PagamentoStatus buscarStatusPagamento(String descricao) {
                return pagamentoStatusRepository
                        .findByDescricaoIgnoreCase(descricao)
                        .orElseThrow(() -> new IllegalStateException(
                                "Status " + descricao + " não cadastrado."));
        }

        private void validarUsuario(Usuario usuario) {
                if (usuario == null || usuario.getId() == null) {
                        throw new IllegalArgumentException(
                                "Informe um usuário válido.");
                }
        }

        private void validarProprietarioReserva(
                Reserva reserva, Usuario usuario) {

                if (reserva.getUsuario() == null
                        || reserva.getUsuario().getId() == null
                        || !reserva.getUsuario().getId().equals(usuario.getId())) {
                        throw new ResponseStatusException(
                                HttpStatus.FORBIDDEN,
                                "Você não tem permissão para acessar esta reserva.");
                }
        }

        public void registrarFalhaReconciliacao(String orderId, Usuario responsavel, boolean webhook,
                        RuntimeException erro) {
                var autor = webhook ? RegistroLog.sistema(RegistroLog.WEBHOOK) : RegistroLog.autor(responsavel);
                registrarFalhaIntegracao("ReconciliacaoPagamentoFalhou", "Falha ao reconciliar a cobrança com o Mercado Pago.",
                        responsavel, autor, null, orderId, erro, RegistroLog.dados());
        }

        private void registrarFalhaIntegracao(String acao, String descricao, Usuario responsavel,
                        RegistroLog.Autor autor, Long pagamentoId, String orderId, RuntimeException erro,
                        Map<String, Object> contexto) {
                var independente = new TransactionTemplate(transacao.getTransactionManager());
                independente.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
                try {
                        independente.executeWithoutResult(status -> {
                                Pagamento pagamento = pagamentoId != null
                                        ? pagamentoRepository.findById(pagamentoId).orElse(null)
                                        : orderId == null ? null : pagamentoRepository.bloquearPorOrder(orderId).orElse(null);
                                if (orderId != null && pagamento == null) return;
                                String codigo = erro instanceof RestClientException ? "FALHA_COMUNICACAO_PROVEDOR"
                                        : "RESPOSTA_INVALIDA_OU_DIVERGENTE";
                                var detalhes = pagamento == null ? RegistroLog.dados() : RegistroLog.pagamento(pagamento);
                                detalhes.putAll(contexto);
                                detalhes.put("codigoErro", codigo);
                                LogPagamento log = new LogPagamento();
                                log.setAcao(acao);
                                log.setData_hora(HorarioLocaSport.agoraUtc());
                                log.setUsuario(responsavel);
                                log.setPagamento(pagamento);
                                String anterior = pagamento == null ? null : RegistroLog.status(pagamento);
                                RegistroLog.preencher(log, autor, descricao, anterior, anterior, "Falha", detalhes);
                                logPagamentoRepository.save(log);
                        });
                } catch (RuntimeException falhaAoRegistrar) {
                        org.slf4j.LoggerFactory.getLogger(PagamentoService.class)
                                .warn("Não foi possível persistir a falha de integração. Ação: {}", acao);
                }
        }

        private void registrarConfirmacaoReserva(Reserva reserva, Pagamento pagamento, Usuario responsavel,
                        RegistroLog.Autor autor, String anterior, String descricao) {
                var detalhes = RegistroLog.dados("pagamentoId", pagamento.getId(), "percentualTaxa",
                        pagamento.getPercentualTaxa(), "valorCobrado", pagamento.getValorTaxa(), "valorRestante",
                        pagamento.getValorRestante(), "simulado", pagamento.isAprovacaoSimulada());
                logReservaRepository.save(RegistroLog.logReserva(reserva, responsavel, autor,
                        "ConfirmacaoPagamento", descricao, anterior, detalhes));
        }

        private void registrarLog(
                Pagamento pagamento, Usuario usuario, String acao) {

                LogPagamento log = new LogPagamento();
                log.setAcao(acao);
                log.setData_hora(HorarioLocaSport.agoraUtc());
                log.setUsuario(usuario);
                log.setPagamento(pagamento);

                RegistroLog.preencher(log, RegistroLog.autor(usuario), "Pagamento iniciado para a reserva.",
                        null, RegistroLog.status(pagamento), "Iniciado", RegistroLog.pagamento(pagamento));
                logPagamentoRepository.save(log);
        }

        @Transactional
        public void expirarPagamentosPendentes() {

                LocalDateTime agora = HorarioLocaSport.agoraUtc();

                List<Pagamento> pagamentosExpirados =
                        pagamentoRepository.buscarPagamentosPendentesExpirados(agora);

                if (pagamentosExpirados.isEmpty()) {
                        return;
                }

                PagamentoStatus statusExpirado = pagamentoStatusRepository
                        .findByDescricaoIgnoreCase("Expirado")
                        .orElseThrow(() -> new IllegalStateException(
                                "Status de pagamento Expirado não cadastrado."));

                for (Pagamento pagamento : pagamentosExpirados) {

                        if (pagamento.getStatus() == null
                                || !"Pendente".equalsIgnoreCase(
                                pagamento.getStatus().getDescricao())) {
                                continue;
                        }

                        boolean cartao = MetodoCartao.corresponde(pagamento.getMetodoPagamento());
                        if (pagamentoRepository.expirarPagamentoPendente(
                                pagamento.getId(), pagamento.getStatus().getId(), statusExpirado) == 0) continue;

                        if (pagamento.isMercadoPagoCheckoutPro()) cancelamentos.solicitarCancelamentoCobranca(pagamento);

                        LogPagamento log = new LogPagamento();
                        log.setAcao(cartao
                                ? "PagamentoCartaoExpirado" : "PagamentoPixExpirado");
                        log.setData_hora(agora);
                        log.setUsuario(null);
                        log.setPagamento(pagamento);

                        var detalhes = RegistroLog.pagamento(pagamento);
                        detalhes.put("status", "Expirado");
                        RegistroLog.preencher(log, RegistroLog.sistema(RegistroLog.SISTEMA), "Prazo do pagamento expirado.",
                                "Pendente", "Expirado", "Sucesso", detalhes);
                        logPagamentoRepository.save(log);
                }
        }
}
