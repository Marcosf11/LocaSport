
package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.config.HorarioLocaSport;
import com.locasport.LocaSport.dto.CheckoutCartaoResponse;

import com.locasport.LocaSport.model.*;
import com.locasport.LocaSport.repository.*;

import jakarta.transaction.Transactional;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.Set;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PagamentoService {
        private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(PagamentoService.class);

        @org.springframework.beans.factory.annotation.Autowired
        private CancelamentoService cancelamentos;

        @org.springframework.beans.factory.annotation.Autowired
        private TransactionTemplate transacao;

        @org.springframework.beans.factory.annotation.Autowired
        private Clock relogio = Clock.systemUTC();

        LocalDateTime agoraUtc() {
                return HorarioLocaSport.emUtc(relogio.instant());
        }

        private final PagamentoRepository pagamentoRepository;
        private final LogPagamentoRepository logPagamentoRepository;
        private final PagamentoStatusRepository pagamentoStatusRepository;
        private final ReservaRepository reservaRepository;
        private final ReservaStatusRepository reservaStatusRepository;
        private final LogReservaRepository logReservaRepository;
        private final MercadoPagoService mercadoPagoService;

        @org.springframework.beans.factory.annotation.Value("${pagamentos.simulacao-interna.habilitada:false}")
        private boolean simulacaoInternaHabilitada;

        @org.springframework.beans.factory.annotation.Value("${WEBSITE_SITE_NAME:}")
        private String nomeSiteAzure = "";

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

        @org.springframework.beans.factory.annotation.Value("${pagamentos.pix.janela-reenvio-segundos:0}")
        private int janelaReenvioPixSegundos;

        private record TentativaPix(Long reservaId, Long id, LocalDateTime criadaEm, BigDecimal taxa,
                String email, String orderId, boolean nova) {}
        private record PixVinculado(Pagamento pagamento, boolean reservaElegivel) {}

        @Transactional(Transactional.TxType.NOT_SUPPORTED)
        public Pagamento salvar(Pagamento pagamento, Usuario usuario) {
                if (pagamento == null || pagamento.getReserva() == null || pagamento.getReserva().getId() == null) {
                        throw new IllegalArgumentException("Informe uma reserva já cadastrada.");
                }
                String metodo = pagamento.getMetodoPagamento();
                if (metodo == null || !"PIX".equalsIgnoreCase(metodo.trim())) {
                        throw new IllegalArgumentException("No momento, somente Pix está integrado.");
                }

                Long reservaId = pagamento.getReserva().getId();
                TentativaPix tentativa = transacao.execute(ignorado -> prepararPix(reservaId, usuario));
                Map<?, ?> order;
                if (tentativa.nova()) {
                        order = enviarPix(tentativa);
                } else if (tentativa.orderId() != null) {
                        order = mercadoPagoService.consultarOrder(tentativa.orderId());
                } else {
                        if (tentativa.criadaEm() == null) {
                                throw new ResponseStatusException(HttpStatus.CONFLICT, "A tentativa Pix exige reconciliação.");
                        }
                        var recuperada = mercadoPagoService.buscarOrderPix(tentativa.id(), tentativa.criadaEm());
                        if (recuperada.isPresent()) {
                                order = recuperada.get();
                        } else {
                                transacao.executeWithoutResult(ignorado -> autorizarReenvioPix(tentativa, usuario));
                                order = enviarPix(tentativa);
                        }
                }

                PixVinculado resultado = transacao.execute(ignorado ->
                        vincularPix(reservaId, tentativa.id(), usuario, order));
                if (orderAprovada(order)) {
                        transacao.execute(ignorado ->
                                processarOrderMercadoPago(texto(order, "id"), false, usuario));
                        throw new ResponseStatusException(HttpStatus.CONFLICT, "O Pix já foi recebido. Consulte a reserva.");
                }
                if (!resultado.reservaElegivel()) {
                        throw new ResponseStatusException(HttpStatus.CONFLICT, "A reserva não está disponível para pagar.");
                }
                String statusPix = RegistroLog.status(resultado.pagamento());
                if ("Recusado".equalsIgnoreCase(statusPix)) {
                        throw new ResponseStatusException(HttpStatus.CONFLICT,
                                "O Pix foi recusado. Você pode tentar novamente na mesma reserva.");
                }
                if (!"Pendente".equalsIgnoreCase(statusPix)) {
                        throw new ResponseStatusException(HttpStatus.CONFLICT, "A cobrança Pix foi encerrada.");
                }
                if (resultado.pagamento().getQrCodePix() == null) {
                        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "O código Pix ainda não está disponível.");
                }
                return resultado.pagamento();
        }

        private TentativaPix prepararPix(Long reservaId, Usuario usuario) {
                Reserva reserva = bloquearReservaDoUsuario(reservaId, usuario);
                impedirOutroPagamentoAprovado(reservaId);
                var pendente = pagamentoRepository.findFirstByReserva_IdAndStatus_DescricaoIgnoreCaseOrderByIdDesc(
                        reservaId, "Pendente");
                if (pendente.isPresent() && "PIX".equalsIgnoreCase(pendente.get().getMetodoPagamento())) {
                        var pix = pendente.get();
                        return new TentativaPix(reservaId, pix.getId(), pix.getDataCriacao(), pix.getValorTaxa(),
                                reserva.getUsuario().getEmail(), pix.getMercadoPagoOrderId(), false);
                }
                var agora = agoraUtc();
                validarReservaParaPagar(reserva, agora);
                if (pendente.isPresent() || pagamentoRepository.existsByReserva_IdAndStatus_DescricaoIgnoreCase(reservaId, "Pendente")) {
                        throw new ResponseStatusException(HttpStatus.CONFLICT, "Esta reserva já possui um pagamento pendente.");
                }

                bloquearSubstituicaoSemEncerramento(reservaId);
                Pagamento pix = prepararPagamento(reserva, usuario, "PIX", agora);
                var tentativa = new TentativaPix(reservaId, pix.getId(), pix.getDataCriacao(), pix.getValorTaxa(),
                        reserva.getUsuario().getEmail(), null, true);
                logPagamentoRepository.save(RegistroLog.logPagamento(pix, usuario, RegistroLog.autor(usuario),
                        "PixPreparado", "Tentativa Pix persistida antes de consultar o provedor.", "Pendente",
                        "Iniciado", RegistroLog.dados("assinatura", assinaturaPix(tentativa))));
                registrarEnvioPix(pix, usuario);
                return tentativa;
        }

        private void autorizarReenvioPix(TentativaPix tentativa, Usuario usuario) {
                Reserva reserva = buscarReservaPendente(tentativa.reservaId(), usuario, agoraUtc());
                Pagamento pix = pagamentoRepository.bloquearPorId(tentativa.id()).orElseThrow();
                var agora = agoraUtc();
                var ultimoEnvio = logPagamentoRepository.findFirstByPagamento_IdAndAcaoOrderByIdDesc(pix.getId(), "PixEnvioIniciado");
                if (janelaReenvioPixSegundos <= 0 || janelaReenvioPixSegundos > 60
                        || !agora.isBefore(pix.getDataCriacao().plusSeconds(janelaReenvioPixSegundos))
                        || pix.getMercadoPagoOrderId() != null || !"Pendente".equalsIgnoreCase(RegistroLog.status(pix))
                        || ultimoEnvio.isEmpty() || ultimoEnvio.get().getData_hora().plusSeconds(10).isAfter(agora)
                        || !java.util.Objects.equals(tentativa.email(), reserva.getUsuario().getEmail())
                        || logPagamentoRepository.buscarAssinaturaPix(pix.getId()).filter(assinaturaPix(tentativa)::equals).isEmpty()) {
                        throw new ResponseStatusException(HttpStatus.CONFLICT,
                                "A tentativa Pix ainda aguarda confirmação do Mercado Pago.");
                }
                registrarEnvioPix(pix, usuario);
        }

        private void registrarEnvioPix(Pagamento pix, Usuario usuario) {
                logPagamentoRepository.save(RegistroLog.logPagamento(pix, usuario, RegistroLog.autor(usuario),
                        "PixEnvioIniciado", "Envio de tentativa Pix ao Mercado Pago.", "Pendente",
                        "Iniciado", RegistroLog.dados()));
        }

        private static String assinaturaPix(TentativaPix tentativa) {
                String dados = "pix-v1|" + tentativa.id() + "|" + tentativa.taxa().setScale(2).toPlainString() + "|" + tentativa.email();
                try {
                        return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                                .digest(dados.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
                } catch (java.security.NoSuchAlgorithmException erro) {
                        throw new IllegalStateException(erro);
                }
        }

        private Map<?, ?> enviarPix(TentativaPix tentativa) {
                return mercadoPagoService.criarOrderPix(tentativa.id(), tentativa.taxa(), tentativa.email(),
                        "locasport-pagamento-" + tentativa.id());
        }

        @Transactional(Transactional.TxType.NOT_SUPPORTED)
        public boolean recuperarPixNotificado(String orderId) {
                return vincularPixNotificado(orderId, mercadoPagoService.consultarOrder(orderId));
        }

        private boolean vincularPixNotificado(String orderId, Map<?, ?> order) {
                String referencia = texto(order, "external_reference");
                if (referencia.isBlank() && orderAprovada(order)) {
                        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                                "A Order Pix aprovada está sem referência para reconciliação.");
                }
                if (!referencia.startsWith("locasport-pagamento-")) return false;
                if (!orderId.equals(texto(order, "id")) || !referencia.matches("locasport-pagamento-[0-9]{1,19}")) {
                        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "A Order Pix exige reconciliação.");
                }
                Long id = Long.valueOf(referencia.substring("locasport-pagamento-".length()));
                transacao.executeWithoutResult(ignorado -> {
                        Long reservaId = pagamentoRepository.buscarReservaPorPagamento(id).orElseThrow(() ->
                                new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "A tentativa Pix ainda não está vinculada."));
                        vincularPix(reservaId, id, null, order);
                });
                return true;
        }

        private PixVinculado vincularPix(Long reservaId, Long id, Usuario usuario, Map<?, ?> order) {
                Reserva reserva = reservaRepository.buscarPorIdComBloqueio(reservaId).orElseThrow();
                Pagamento pix = pagamentoRepository.bloquearPorId(id).orElseThrow();
                String orderId = texto(order, "id");
                String moeda = texto(order, "currency");
                if (moeda.isBlank()) moeda = texto(order, "currency_id");
                if (!"PIX".equalsIgnoreCase(pix.getMetodoPagamento()) || pix.isMercadoPagoCheckoutPro()
                        || !reservaId.equals(pix.getReserva().getId())
                        || orderId.isBlank() || !("locasport-pagamento-" + id).equals(texto(order, "external_reference"))
                        || !valorIgual(texto(order, "total_amount"), pix.getValorTaxa())
                        || "true".equalsIgnoreCase(texto(order, "live_mode"))
                        || (!moeda.isBlank() && !"BRL".equals(moeda))
                        || (pix.getMercadoPagoOrderId() != null && !pix.getMercadoPagoOrderId().equals(orderId))
                        || !(order.get("transactions") instanceof Map<?, ?> transacoes)
                        || !(transacoes.get("payments") instanceof List<?> itens) || itens.size() != 1
                        || !(itens.getFirst() instanceof Map<?, ?> item)
                        || !valorIgual(texto(item, "amount"), pix.getValorTaxa())
                        || texto(item, "id").isBlank()
                        || (pix.getMercadoPagoPaymentId() != null && !pix.getMercadoPagoPaymentId().equals(texto(item, "id")))
                        || !meioPixCompativel(order, item)) {
                        throw new RestClientException("A Order não corresponde à tentativa Pix persistida.");
                }

                var agora = agoraUtc();
                boolean elegivel = "Pendente".equalsIgnoreCase(RegistroLog.status(reserva))
                        && (reserva.getDataExpiracao() == null || reserva.getDataExpiracao().isAfter(agora))
                        && !pagamentoRepository.existsByReserva_IdAndStatus_DescricaoIgnoreCase(reservaId, "Aprovado");
                if (!"Pendente".equalsIgnoreCase(RegistroLog.status(pix))) return new PixVinculado(pix, elegivel);

                boolean primeiroVinculo = pix.getMercadoPagoOrderId() == null;
                pix.setMercadoPagoOrderId(orderId);
                pix.setMercadoPagoPaymentId(texto(item, "id"));
                atualizarEstadoTerminalPix(pix, order, usuario);
                if ("Pendente".equalsIgnoreCase(RegistroLog.status(pix))) registrarPrazoPix(pix, item);
                Map<?, ?> meio = item.get("payment_method") instanceof Map<?, ?> dadosMeio ? dadosMeio : Map.of();
                if ("Pendente".equalsIgnoreCase(RegistroLog.status(pix)) && !orderAprovada(order)) {
                        if (pix.getQrCodePix() == null && !texto(meio, "qr_code").isBlank()) {
                                pix.setQrCodePix(texto(meio, "qr_code"));
                                String base64 = texto(meio, "qr_code_base64");
                                if (!base64.isBlank()) pix.setQrCodeBase64(base64);
                        }
                        var prazo = prazoEfetivo(pix);
                        elegivel = elegivel && (prazo == null || agora.isBefore(prazo));
                        if (!elegivel) cancelamentos.solicitarCancelamentoCobranca(pix);
                }
                Pagamento salvo = pagamentoRepository.save(pix);
                if (primeiroVinculo) {
                        var autor = usuario == null ? RegistroLog.sistema(RegistroLog.WEBHOOK) : RegistroLog.autor(usuario);
                        logPagamentoRepository.save(RegistroLog.logPagamento(salvo, usuario, autor,
                                "PixVinculado", "Order vinculada à tentativa Pix.", "Pendente", "Sucesso", RegistroLog.dados()));
                }
                return new PixVinculado(salvo, elegivel);
        }

        static boolean orderAprovada(Map<?, ?> order) {
                return "processed".equalsIgnoreCase(texto(order, "status"))
                        && "accredited".equalsIgnoreCase(texto(order, "status_detail"));
        }

        private static boolean meioPixCompativel(Map<?, ?> order, Map<?, ?> item) {
                Object dados = item.get("payment_method");
                if (dados == null) return orderEncerradaSemPagamento(order);
                return dados instanceof Map<?, ?> meio && "pix".equals(texto(meio, "id"))
                        && "bank_transfer".equals(texto(meio, "type"));
        }

        private void atualizarEstadoTerminalPix(Pagamento pix, Map<?, ?> order, Usuario usuario) {
                if (!orderEncerradaSemPagamento(order)) {
                        if (Set.of("failed", "canceled", "expired").contains(texto(order, "status"))) {
                                throw new RestClientException("O encerramento da Order Pix ainda não foi confirmado.");
                        }
                        return;
                }
                boolean recusado = "failed".equals(texto(order, "status"))
                        && !"expired".equals(texto(order, "status_detail"));
                pix.setStatus(buscarStatusPagamento(recusado ? "Recusado" : "Expirado"));
                if (recusado) {
                        var autor = usuario == null ? RegistroLog.sistema(RegistroLog.WEBHOOK) : RegistroLog.autor(usuario);
                        logPagamentoRepository.save(RegistroLog.logPagamento(pix, usuario, autor,
                                "PixRecusadoMercadoPago", "Recusa definitiva da cobrança Pix confirmada pelo Mercado Pago.",
                                "Pendente", "Recusado", RegistroLog.dados("statusExterno", texto(order, "status"))));
                } else {
                        registrarEncerramentoExterno(pix, order);
                }
        }

        private static boolean valorAusenteOuZero(String valor) {
                return valor.isBlank() || valorIgual(valor, BigDecimal.ZERO);
        }

        public CheckoutCartaoResponse iniciarCartao(Long reservaId, MetodoCartao metodo, Usuario usuario) {
                if (reservaId == null || metodo == null) {
                        throw new IllegalArgumentException("Informe a reserva e o tipo de cartão.");
                }
                if (metodo != MetodoCartao.CARTAO_CREDITO) {
                        throw new IllegalArgumentException("O checkout aceita apenas cartão de crédito.");
                }

                Long pagamentoId = transacao.execute(status -> prepararCheckoutCartao(reservaId, metodo, usuario));
                return transacao.execute(status -> criarCheckoutCartao(reservaId, pagamentoId, usuario));
        }

        private Long prepararCheckoutCartao(Long reservaId, MetodoCartao metodo, Usuario usuario) {
                LocalDateTime agoraUtc = agoraUtc();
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
                                throw new ResponseStatusException(HttpStatus.CONFLICT,
                                        "Esta reserva já possui outro pagamento pendente.");
                        }
                        return anterior.getId();
                }
                bloquearSubstituicaoSemEncerramento(reservaId);
                mercadoPagoService.validarConfiguracaoCartao();
                Pagamento pagamento = prepararPagamento(reserva, usuario, metodo.name(), agoraUtc.withNano(0));
                pagamento.setMercadoPagoCheckoutPro(true);
                pagamento.setDataExpiracao(prazo.withNano(0));
                return pagamento.getId();
        }

        private CheckoutCartaoResponse criarCheckoutCartao(Long reservaId, Long pagamentoId, Usuario usuario) {
                LocalDateTime agoraUtc = agoraUtc();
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
                return respostaCartao(atualizado, agoraUtc());
        }

        @Transactional
        public CheckoutCartaoResponse consultarCartao(Long reservaId, Usuario usuario) {
                validarUsuario(usuario);
                Pagamento pagamento = pagamentoRepository
                        .findFirstByReserva_IdAndReserva_Usuario_IdAndMetodoPagamentoInOrderByIdDesc(
                                reservaId, usuario.getId(), List.of(MetodoCartao.CARTAO_CREDITO.name(),
                                        MetodoCartao.CARTAO_DEBITO.name()))
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pagamento de cartão não encontrado."));
                CheckoutCartaoResponse resposta = respostaCartao(pagamento, agoraUtc());
                if (resposta.checkoutUrl() != null
                        && pagamentoRepository.existsByReserva_IdAndStatus_DescricaoIgnoreCase(reservaId, "Aprovado")) {
                        return CheckoutCartaoResponse.de(pagamento, null);
                }
                return resposta;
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
                Reserva reserva = bloquearReservaDoUsuario(reservaId, usuario);
                impedirOutroPagamentoAprovado(reservaId);
                validarReservaParaPagar(reserva, agoraUtc);
                return reserva;
        }

        private Reserva bloquearReservaDoUsuario(Long reservaId, Usuario usuario) {
                validarUsuario(usuario);

                Reserva reserva = reservaRepository.buscarPorIdComBloqueio(
                                reservaId)
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND, "Reserva não encontrada."));

                validarProprietarioReserva(reserva, usuario);
                return reserva;
        }

        private void impedirOutroPagamentoAprovado(Long reservaId) {
                if (pagamentoRepository.existsByReserva_IdAndStatus_DescricaoIgnoreCase(reservaId, "Aprovado")) {
                        throw new ResponseStatusException(HttpStatus.CONFLICT,
                                "Esta reserva já possui um pagamento aprovado.");
                }
        }

        private void validarReservaParaPagar(Reserva reserva, LocalDateTime agoraUtc) {
                if (reserva.getStatus() == null
                        || !"Pendente".equalsIgnoreCase(
                        reserva.getStatus().getDescricao())) {
                        throw new IllegalArgumentException(
                                "Só é possível pagar uma reserva pendente.");
                }

                if (reserva.getDataExpiracao() != null && !reserva.getDataExpiracao().isAfter(agoraUtc)) {
                        throw new IllegalArgumentException("O prazo para pagar esta reserva terminou.");
                }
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

                if (!CapacidadeMonetaria.cabeEmDecimalDeCentavos(valorTotal, 10)
                        || !CapacidadeMonetaria.cabeEmDecimalDeCentavos(valorTaxa, 10)
                        || !CapacidadeMonetaria.cabeEmDecimalDeCentavos(valorRestante, 10)) {
                        throw new IllegalArgumentException("Os valores calculados excedem a capacidade de armazenamento do pagamento.");
                }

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

                if (!simulacaoInternaHabilitada || !nomeSiteAzure.isBlank()) {
                        throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                                "A simulação interna de pagamento está desabilitada.");
                }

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
                        pagamento.setDataConfirmacao(agoraUtc());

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

                var dados = bloquearOrder(orderId, origemWebhookCheckoutPro);
                Map<?, ?> order = dados.pagamento().isMercadoPagoCheckoutPro()
                        ? mercadoPagoService.consultarOrder(orderId, true) : mercadoPagoService.consultarOrder(orderId);
                return reconciliarOrderConsultada(dados.pagamento(), dados.reserva(), order, responsavel, autor, agoraUtc());
        }

        private record OrderBloqueada(Reserva reserva, Pagamento pagamento) {}

        private OrderBloqueada bloquearOrder(String orderId, Boolean origemWebhookCheckoutPro) {
                Long reservaId = pagamentoRepository.buscarReservaPorOrder(orderId)
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pagamento não encontrado."));
                Reserva reserva = reservaRepository.buscarPorIdComBloqueio(reservaId)
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reserva não encontrada."));
                Pagamento pagamento = pagamentoRepository.bloquearPorOrder(orderId)
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pagamento não encontrado."));

                if (origemWebhookCheckoutPro != null && origemWebhookCheckoutPro != pagamento.isMercadoPagoCheckoutPro()) {
                        throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Pagamento não encontrado nesta aplicação.");
                }

                return new OrderBloqueada(reserva, pagamento);
        }

        record OrderDaInbox(String id, boolean checkoutPro, Map<?, ?> order,
                LocalDateTime observadaEm, LocalDateTime aprovadaEm) {}

        OrderDaInbox consultarOrderDaInbox(String orderId, boolean checkoutPro) {
                Map<?, ?> order = checkoutPro ? mercadoPagoService.consultarOrder(orderId, true)
                        : mercadoPagoService.consultarOrder(orderId);
                LocalDateTime observadaEm = agoraUtc();
                return new OrderDaInbox(orderId, checkoutPro, order, observadaEm, consultarAprovacaoDaOrder(order, checkoutPro, true));
        }

        void aplicarOrderDaInbox(OrderDaInbox consulta) {
                String orderId = consulta.id();
                if (!consulta.checkoutPro() && pagamentoRepository.buscarReservaPorOrder(orderId).isEmpty()) {
                        vincularPixNotificado(orderId, consulta.order());
                }
                var dados = bloquearOrder(orderId, consulta.checkoutPro());
                reconciliarOrderConsultada(dados.pagamento(), dados.reserva(), consulta.order(), null,
                        RegistroLog.sistema(RegistroLog.WEBHOOK), consulta.observadaEm(), p -> consulta.aprovadaEm());
        }

        private LocalDateTime consultarAprovacaoDaOrder(Map<?, ?> order, boolean checkoutPro, boolean propagar) {
                if (!orderAprovada(order) || !(order.get("transactions") instanceof Map<?, ?> transacoes)
                        || !(transacoes.get("payments") instanceof List<?> itens)) return null;
                for (Object item : itens) {
                        if (item instanceof Map<?, ?> transacao && orderAprovada(transacao)) {
                                String referencia = texto(transacao, "reference_id");
                                var valor = new BigDecimal(texto(order, "total_amount"));
                                return propagar ? mercadoPagoService.consultarAprovacao(referencia, checkoutPro, valor, true)
                                        : mercadoPagoService.consultarAprovacao(referencia, checkoutPro, valor);
                        }
                }
                return null;
        }

        Pagamento reconciliarOrderConsultada(Pagamento pagamento, Reserva reserva, Map<?, ?> order,
                        Usuario responsavel, RegistroLog.Autor autor, LocalDateTime observadaEm) {
                return reconciliarOrderConsultada(pagamento, reserva, order, responsavel, autor, observadaEm,
                        p -> consultarAprovacaoEfetiva(order, p));
        }

        private Pagamento reconciliarOrderConsultada(Pagamento pagamento, Reserva reserva, Map<?, ?> order,
                        Usuario responsavel, RegistroLog.Autor autor, LocalDateTime observadaEm,
                        Function<Pagamento, LocalDateTime> consultarAprovacao) {
                String orderId = pagamento.getMercadoPagoOrderId();
                if (!orderId.equals(texto(order, "id")) || "true".equalsIgnoreCase(texto(order, "live_mode"))) {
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

                String moeda = texto(order, "currency");
                if (moeda.isBlank()) moeda = texto(order, "currency_id");
                if (!moeda.isBlank() && !"BRL".equals(moeda)) {
                        throw new IllegalStateException("A moeda da Order não corresponde à cobrança da reserva.");
                }

                // Uma entrega antiga pode conter uma consulta anterior ao estorno já registrado.
                if (pagamento.getDataEstorno() != null || "Estornado".equalsIgnoreCase(RegistroLog.status(pagamento))) {
                        return pagamento;
                }

                String status = String.valueOf(order.get("status"));

                boolean cartao = MetodoCartao.corresponde(pagamento.getMetodoPagamento());
                if (!orderAprovada(order)) {
                        if (cartao && orderEncerradaSemPagamento(order)) {
                                encerrarCheckoutCartao(pagamento, "failed".equals(status) ? "Recusado" : "Expirado",
                                        responsavel, autor, status);
                                registrarEncerramentoExterno(pagamento, order);
                        } else if ("PIX".equalsIgnoreCase(pagamento.getMetodoPagamento())
                                && orderEncerradaSemPagamento(order)) {
                                if ("Pendente".equalsIgnoreCase(RegistroLog.status(pagamento))) {
                                        return vincularPix(reserva.getId(), pagamento.getId(), responsavel, order).pagamento();
                                }
                                registrarEncerramentoExterno(pagamento, order);
                        }
                        return pagamento;
                }

                if (cartao) {
                        validarCartaoAprovado(order, pagamento);
                } else {
                        validarPixAprovado(order, pagamento);
                        var transacoes = (Map<?, ?>) order.get("transactions");
                        if (!"Aprovado".equalsIgnoreCase(RegistroLog.status(pagamento)) || pagamento.isAprovacaoSimulada()) {
                                registrarPrazoPix(pagamento, (Map<?, ?>) ((List<?>) transacoes.get("payments")).getFirst());
                        }
                }
                BigDecimal valorPago = null;
                try {
                        String recebido = texto(order, "total_paid_amount");
                        if (recebido.isBlank() && order.get("transactions") instanceof Map<?, ?> transacoes
                                && transacoes.get("payments") instanceof List<?> itens && itens.size() == 1
                                && itens.getFirst() instanceof Map<?, ?> item) recebido = texto(item, "paid_amount");
                        if (!recebido.isBlank()) valorPago = new BigDecimal(recebido);
                } catch (NumberFormatException ignorado) {
                        // O campo opcional de auditoria não altera o processamento da aprovação.
                }
                confirmarPagamentoMercadoPago(pagamento, reserva, responsavel, autor, valorPago, moeda, observadaEm, consultarAprovacao);
                return pagamento;
        }

        private static void registrarPrazoPix(Pagamento pagamento, Map<?, ?> transacao) {
                String expiracao = texto(transacao, "date_of_expiration");
                if (pagamento.getDataExpiracao() == null && !expiracao.isBlank()) {
                        pagamento.setDataExpiracao(HorarioLocaSport.emUtc(OffsetDateTime.parse(expiracao).toInstant()));
                }
        }

        static void validarPixAprovado(Map<?, ?> order, Pagamento pagamento) {
                String idPix = pagamento.getMercadoPagoPaymentId();
                if (!"PIX".equalsIgnoreCase(pagamento.getMetodoPagamento()) || idPix == null || idPix.isBlank()
                        || !(order.get("transactions") instanceof Map<?, ?> transacoes)
                        || !(transacoes.get("payments") instanceof List<?> pagamentos)
                        || pagamentos.size() != 1 || !(pagamentos.getFirst() instanceof Map<?, ?> pix)
                        || !idPix.equals(texto(pix, "id"))
                        || !"processed".equals(texto(pix, "status"))
                        || !"accredited".equals(texto(pix, "status_detail"))
                        || !valorIgual(texto(pix, "amount"), pagamento.getValorTaxa())
                        || !(pix.get("payment_method") instanceof Map<?, ?> metodo)
                        || !"pix".equals(texto(metodo, "id"))
                        || !"bank_transfer".equals(texto(metodo, "type"))) {
                        throw new IllegalStateException("A transação Pix creditada não corresponde à cobrança da reserva.");
                }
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
                        RegistroLog.Autor autor, BigDecimal valorPago, String moeda, LocalDateTime observadaEm,
                        Function<Pagamento, LocalDateTime> consultarAprovacao) {

                String statusPagamento = pagamento.getStatus() == null
                        ? ""
                        : pagamento.getStatus().getDescricao();

                if (("Aprovado".equalsIgnoreCase(statusPagamento) && !pagamento.isAprovacaoSimulada())
                        || pagamento.getDataEstorno() != null) {
                        return;
                }

                boolean conciliavel = Set.of("pendente", "expirado", "recusado")
                        .contains(statusPagamento.toLowerCase(java.util.Locale.ROOT));

                var quitacao = cancelamentos.classificarQuitacao(pagamento);
                if (!conciliavel && !pagamento.isAprovacaoSimulada()
                        && quitacao != CancelamentoService.Quitacao.OUTRA_ORDER
                        && (reserva.getStatus() == null || !"Cancelada".equalsIgnoreCase(reserva.getStatus().getDescricao()))) {
                        throw new IllegalStateException(
                                "O status local não permite reconciliar a aprovação.");
                }

                LocalDateTime agora = agoraUtc();

                String statusReserva = reserva.getStatus() == null
                        ? ""
                        : reserva.getStatus().getDescricao();

                boolean reservaPendente =
                        "Pendente".equalsIgnoreCase(statusReserva);

                LocalDateTime prazo = prazoEfetivo(pagamento);
                LocalDateTime aprovadaEm = consultarAprovacao.apply(pagamento);
                // Uma consulta concluída antes do vencimento comprova que o crédito já existia.
                LocalDateTime limiteSuperior = aprovadaEm == null ? observadaEm : aprovadaEm;
                boolean dentroDoPrazo = prazo == null || limiteSuperior.isBefore(prazo);
                boolean outraOrder = quitacao == CancelamentoService.Quitacao.OUTRA_ORDER;
                boolean excedente = outraOrder && valorPago != null && valorPago.compareTo(pagamento.getValorTaxa()) == 0
                        && ("BRL".equals(moeda) || (moeda.isBlank() && aprovadaEm != null));
                boolean revisarQuitacao = quitacao == CancelamentoService.Quitacao.INDETERMINADA
                        || (outraOrder && !excedente);

                PagamentoStatus aprovado = pagamentoStatusRepository
                        .findByDescricaoIgnoreCase("Aprovado")
                        .orElseThrow(() -> new IllegalStateException(
                                "Status de pagamento Aprovado não cadastrado."));

                pagamento.setStatus(aprovado);
                pagamento.setAprovacaoSimulada(false);
                pagamento.setDataConfirmacao(aprovadaEm);

                String acaoLog;

                if (excedente || revisarQuitacao) {
                        acaoLog = excedente ? CancelamentoService.PAGAMENTO_EXCEDENTE : CancelamentoService.QUITACAO_EM_REVISAO;
                } else if (reservaPendente && dentroDoPrazo
                                && (valorPago == null || valorPago.compareTo(pagamento.getValorTaxa()) == 0)) {

                        ReservaStatus confirmada = reservaStatusRepository
                                .findByDescricaoIgnoreCase("Confirmada")
                                .orElseThrow(() -> new IllegalStateException(
                                        "Status de reserva Confirmada não cadastrado."));

                        // O instante de confirmação local serve como evidência de quitação anterior ao cancelamento.
                        if (aprovadaEm == null) pagamento.setDataConfirmacao(observadaEm);
                        reserva.setStatus(confirmada);
                        if (MetodoCartao.corresponde(pagamento.getMetodoPagamento())) reserva.setStatus_Pagamento(true);
                        reservaRepository.save(reserva);

                        registrarConfirmacaoReserva(reserva, pagamento, responsavel, autor, statusReserva,
                                "Reserva confirmada após aprovação do pagamento pelo Mercado Pago.");
                        acaoLog = "PagamentoAprovadoMercadoPago";

                } else {
                        acaoLog = reservaPendente ? CancelamentoService.RECEBIMENTO_SEM_CONFIRMACAO
                                : "PagamentoAprovadoMercadoPagoReservaCanceladaOuExpirada";
                        cancelamentos.tratarAprovacaoTardia(pagamento, aprovadaEm, valorPago, autor.origem());
                }

                pagamentoRepository.save(pagamento);

                logPagamentoRepository.save(RegistroLog.logPagamento(pagamento, responsavel, autor, acaoLog,
                        excedente ? "Recebimento excedente aprovado pelo Mercado Pago."
                                : revisarQuitacao ? "Recebimento aprovado. Quitação requer revisão."
                                : "Pagamento aprovado pelo Mercado Pago.", statusPagamento,
                        revisarQuitacao ? "Pendente" : "Sucesso",
                        RegistroLog.dados("valorPago", valorPago, "statusReserva", RegistroLog.status(reserva),
                                "aprovadaEmProvedor", aprovadaEm, "observadaEmUtc", observadaEm,
                                "processadaEmUtc", agora)));
                if (excedente) cancelamentos.enfileirarEstornoExcedente(pagamento, autor.origem());

        }

        LocalDateTime consultarAprovacaoEfetiva(Map<?, ?> order, Pagamento pagamento) {
                return consultarAprovacaoEfetiva(order, pagamento, false);
        }

        LocalDateTime consultarAprovacaoEfetiva(Map<?, ?> order, Pagamento pagamento, boolean propagarFalha) {
                if (pagamento.getMercadoPagoPaymentId() == null
                        || !(order.get("transactions") instanceof Map<?, ?> transacoes)
                        || !(transacoes.get("payments") instanceof List<?> itens)) return null;
                for (Object item : itens) {
                        if (item instanceof Map<?, ?> transacao
                                && pagamento.getMercadoPagoPaymentId().equals(texto(transacao, "id"))) {
                                String referencia = texto(transacao, "reference_id");
                                return propagarFalha
                                        ? mercadoPagoService.consultarAprovacaoParaOperacao(referencia,
                                                pagamento.isMercadoPagoCheckoutPro(), pagamento.getValorTaxa())
                                        : mercadoPagoService.consultarAprovacao(referencia, pagamento.isMercadoPagoCheckoutPro(),
                                                pagamento.getValorTaxa());
                        }
                }
                return null;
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
                log.setData_hora(agoraUtc());
                log.setUsuario(usuario);
                log.setReserva(reservaSalva);

                var detalhes = RegistroLog.reserva(reservaSalva);
                detalhes.putAll(RegistroLog.dados("percentualTaxa", percentualTaxa,
                        "valorCobrado", BigDecimal.ZERO, "valorRestante", reservaSalva.getValor()));
                RegistroLog.preencher(log, RegistroLog.autor(usuario), "Reserva confirmada sem taxa de reserva.",
                        "Pendente", RegistroLog.status(reservaSalva), "Sucesso", detalhes);
                logReservaRepository.save(log);

                cancelamentos.notificarConfirmacao(reservaSalva, true);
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

        private void registrarConfirmacaoReserva(Reserva reserva, Pagamento pagamento, Usuario responsavel,
                        RegistroLog.Autor autor, String anterior, String descricao) {
                var detalhes = RegistroLog.dados("pagamentoId", pagamento.getId(), "percentualTaxa",
                        pagamento.getPercentualTaxa(), "valorCobrado", pagamento.getValorTaxa(), "valorRestante",
                        pagamento.getValorRestante(), "simulado", pagamento.isAprovacaoSimulada());
                logReservaRepository.save(RegistroLog.logReserva(reserva, responsavel, autor,
                        "ConfirmacaoPagamento", descricao, anterior, detalhes));
                cancelamentos.notificarConfirmacao(reserva, false);
        }

        private void registrarLog(
                Pagamento pagamento, Usuario usuario, String acao) {

                LogPagamento log = new LogPagamento();
                log.setAcao(acao);
                log.setData_hora(agoraUtc());
                log.setUsuario(usuario);
                log.setPagamento(pagamento);

                RegistroLog.preencher(log, RegistroLog.autor(usuario), "Pagamento iniciado para a reserva.",
                        null, RegistroLog.status(pagamento), "Iniciado", RegistroLog.pagamento(pagamento));
                logPagamentoRepository.save(log);
        }

        static LocalDateTime prazoEfetivo(Pagamento pagamento) {
                LocalDateTime reserva = pagamento.getReserva().getDataExpiracao();
                LocalDateTime cobranca = pagamento.getDataExpiracao();
                if (cobranca != null && pagamento.getDataCriacao() != null
                        && cobranca.isBefore(pagamento.getDataCriacao())) cobranca = null;
                return cobranca != null && (reserva == null || cobranca.isBefore(reserva)) ? cobranca : reserva;
        }

        static boolean orderEncerradaSemPagamento(Map<?, ?> order) {
                var terminais = Set.of("failed", "canceled", "expired");
                if (!terminais.contains(texto(order, "status"))
                        || !valorAusenteOuZero(texto(order, "total_paid_amount"))) return false;
                if (!order.containsKey("transactions")) return true;
                if (!(order.get("transactions") instanceof Map<?, ?> transacoes)) return false;
                if (!transacoes.containsKey("payments")) return true;
                if (!(transacoes.get("payments") instanceof List<?> itens)) return false;
                return itens.stream().allMatch(item -> item instanceof Map<?, ?> pagamento
                        && terminais.contains(texto(pagamento, "status"))
                        && valorAusenteOuZero(texto(pagamento, "paid_amount")));
        }

        private void bloquearSubstituicaoSemEncerramento(Long reservaId) {
                if (!pagamentoRepository.buscarIdsExpiradosSemConfirmacao(reservaId).isEmpty()) {
                        throw new ResponseStatusException(HttpStatus.CONFLICT,
                                "Aguarde a confirmação do encerramento da cobrança anterior.");
                }
        }

        private void registrarEncerramentoExterno(Pagamento pagamento, Map<?, ?> order) {
                if (!"Expirado".equalsIgnoreCase(RegistroLog.status(pagamento))
                        || logPagamentoRepository.existsByPagamento_IdAndAcaoIn(pagamento.getId(),
                                List.of("CobrancaEncerradaNoProvedor", "CobrancaCanceladaReconciliada"))) return;
                logPagamentoRepository.save(RegistroLog.logPagamento(pagamento, null,
                        RegistroLog.sistema(RegistroLog.SISTEMA), "CobrancaEncerradaNoProvedor",
                        "Encerramento confirmado pelo Mercado Pago.", "Expirado", "Sucesso",
                        RegistroLog.dados("statusExterno", texto(order, "status"))));
        }

        private final LoteExpiracao expiracoes = new LoteExpiracao();

        public void expirarPagamentosPendentes() {
                var agora = agoraUtc();
                expiracoes.executar((ultimo, pagina) -> pagamentoRepository.buscarCobrancasParaExpirar(agora, ultimo, pagina),
                        this::encaminharExpiracao, log, "cobrança");
        }

        private void encaminharExpiracao(Long id) {
                var inicial = pagamentoRepository.findById(id).orElseThrow();
                Long reservaId = inicial.getReserva().getId();
                var consulta = "Expirado".equalsIgnoreCase(RegistroLog.status(inicial)) ? consultarCobranca(inicial) : null;
                transacao.executeWithoutResult(tx -> {
                        var reserva = reservaRepository.buscarPorIdComBloqueio(reservaId).orElseThrow();
                        var pagamento = pagamentoRepository.bloquearPorId(id).orElseThrow();
                        if (!reservaId.equals(pagamento.getReserva().getId())) return;
                        var prazo = prazoEfetivo(pagamento);
                        if ("Expirado".equalsIgnoreCase(RegistroLog.status(pagamento))) {
                                if (consulta == null || !pagamentoRepository.buscarIdsExpiradosSemConfirmacao(reservaId).contains(id)) return;
                                aplicarConsulta(pagamento, reserva, consulta);
                                if (!pagamentoRepository.buscarIdsExpiradosSemConfirmacao(reservaId).contains(id)) return;
                        } else if (!"Pendente".equalsIgnoreCase(RegistroLog.status(pagamento))
                                || prazo == null || agoraUtc().isBefore(prazo)) return;
                        cancelamentos.solicitarCancelamentoCobranca(pagamento);
                });
        }

        private Set<Long> cobrancasDaReserva(Long reservaId) {
                var ids = new LinkedHashSet<>(pagamentoRepository.buscarIdsPendentesDaReserva(reservaId));
                ids.addAll(pagamentoRepository.buscarIdsExpiradosSemConfirmacao(reservaId));
                return ids;
        }

        Map<Long, ConsultaExpiracao> consultarAntesDeExpirar(Long reservaId) {
                var consultas = new java.util.HashMap<Long, ConsultaExpiracao>();
                for (Long id : cobrancasDaReserva(reservaId)) {
                        consultas.put(id, consultarCobranca(pagamentoRepository.findById(id).orElseThrow()));
                }
                return consultas;
        }

        void reconciliarAntesDeExpirarReserva(Reserva reserva, Map<Long, ConsultaExpiracao> consultas) {
                // Ler novamente após bloquear a reserva: uma nova cobrança exige nova consulta ao provedor.
                for (Long id : cobrancasDaReserva(reserva.getId())) {
                        Pagamento pagamento = pagamentoRepository.bloquearPorId(id).orElseThrow();
                        aplicarConsulta(pagamento, reserva, consultas.get(id));
                        if ("Pendente".equalsIgnoreCase(RegistroLog.status(pagamento))) {
                                cancelamentos.solicitarCancelamentoCobranca(pagamento);
                        }
                }
        }

        record ConsultaExpiracao(String orderId, boolean checkout, Map<?, ?> order,
                LocalDateTime observadaEm, LocalDateTime aprovadaEm) {}

        private ConsultaExpiracao consultarCobranca(Pagamento pagamento) {
                String id = pagamento.getMercadoPagoOrderId();
                boolean checkout = pagamento.isMercadoPagoCheckoutPro();
                if (id == null) return new ConsultaExpiracao(null, checkout, null, null, null);
                var order = checkout ? mercadoPagoService.consultarOrder(id, true) : mercadoPagoService.consultarOrder(id);
                return prepararConsulta(pagamento, order);
        }

        ConsultaExpiracao prepararConsulta(Pagamento pagamento, Map<?, ?> order) {
                var instante = agoraUtc();
                var checkout = pagamento.isMercadoPagoCheckoutPro();
                LocalDateTime aprovada = null;
                if (orderAprovada(order) && !"Aprovado".equalsIgnoreCase(RegistroLog.status(pagamento))) {
                        if (MetodoCartao.corresponde(pagamento.getMetodoPagamento())) {
                                var tipo = MetodoCartao.valueOf(pagamento.getMetodoPagamento()).getTipoMercadoPago();
                                validarTransacaoCartao(order, pagamento.getValorTaxa(), tipo, checkout);
                        } else {
                                validarPixAprovado(order, pagamento);
                        }
                        aprovada = consultarAprovacaoDaOrder(order, checkout, false);
                }
                return new ConsultaExpiracao(pagamento.getMercadoPagoOrderId(), checkout, order, instante, aprovada);
        }

        void aplicarConsulta(Pagamento pagamento, Reserva reserva, ConsultaExpiracao consulta) {
                if (consulta == null || !java.util.Objects.equals(consulta.orderId(), pagamento.getMercadoPagoOrderId())
                        || consulta.checkout() != pagamento.isMercadoPagoCheckoutPro()
                        || !reserva.getId().equals(pagamento.getReserva().getId())) {
                        throw new java.util.ConcurrentModificationException("Cobrança alterada durante a conciliação.");
                }
                if (consulta.orderId() != null) {
                        reconciliarOrderConsultada(pagamento, reserva, consulta.order(), null,
                                RegistroLog.sistema(RegistroLog.SISTEMA), consulta.observadaEm(), p -> consulta.aprovadaEm());
                }
        }
}
