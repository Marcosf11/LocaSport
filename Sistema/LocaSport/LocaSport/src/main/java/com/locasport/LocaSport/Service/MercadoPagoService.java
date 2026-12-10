
package com.locasport.LocaSport.Service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import com.locasport.LocaSport.config.HorarioLocaSport;
import java.util.UUID;
import java.util.regex.Pattern;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Service
public class MercadoPagoService {

    private static final Logger log =
            LoggerFactory.getLogger(MercadoPagoService.class);

    private static final ObjectMapper ERROS_JSON = new ObjectMapper();
    private static final List<String> TIPOS_EXCLUIDOS_CHECKOUT_CREDITO =
            List.of("debit_card", "ticket", "atm", "bank_transfer", "account_money",
                    "digital_currency", "prepaid_card");
    private static final Pattern CAMPO_CHECKOUT = Pattern.compile(
            "(?<![a-zA-Z0-9_])(expiration_time|not_allowed_types|not_allowed_ids|max_installments|"
                    + "capture_mode|processing_mode|external_reference|total_amount|unit_price|quantity|"
                    + "payer[./]email|email)(?![a-zA-Z0-9_])");

    private final RestClient mercadoPagoRestClient;

    @org.springframework.beans.factory.annotation.Value("${mercadopago.cartao.access-token:}")
    private String cartaoAccessToken;

    public void validarConfiguracaoCartao() {
        if (cartaoAccessToken == null || cartaoAccessToken.isBlank()) {
            throw new CheckoutCartaoException("As credenciais do checkout de cartão não estão configuradas.");
        }
    }

    private RestClient cliente(boolean checkoutPro) {
        if (!checkoutPro) return mercadoPagoRestClient;
        validarConfiguracaoCartao();
        return mercadoPagoRestClient.mutate()
                .defaultHeaders(headers -> headers.setBearerAuth(cartaoAccessToken.trim()))
                .build();
    }

    public MercadoPagoService(RestClient mercadoPagoRestClient) {
        this.mercadoPagoRestClient = mercadoPagoRestClient;
    }

    public Map<?, ?> criarOrderPix(
            Long pagamentoId,
            BigDecimal valor,
            String emailPagador,
            String chaveIdempotencia) {

        if (pagamentoId == null || valor == null
                || valor.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                    "O ID do pagamento e um valor positivo são obrigatórios."
            );
        }

        if (emailPagador == null || emailPagador.isBlank()) {
            throw new IllegalArgumentException(
                    "O e-mail do pagador é obrigatório."
            );
        }

        if (chaveIdempotencia == null || chaveIdempotencia.isBlank()) {
            throw new IllegalArgumentException(
                    "A chave de idempotência é obrigatória."
            );
        }

        Map<String, Object> pagamentoPix = Map.of(
                "amount", valor.setScale(2).toPlainString(),
                "payment_method", Map.of(
                        "id", "pix",
                        "type", "bank_transfer"
                ),
                "expiration_time", "PT30M"
        );

        Map<String, Object> dadosOrder = Map.of(
                "type", "online",
                "total_amount", valor.setScale(2).toPlainString(),
                "external_reference", "locasport-pagamento-" + pagamentoId,
                "processing_mode", "automatic",
                "transactions", Map.of(
                        "payments", List.of(pagamentoPix)
                ),
                "payer", Map.of(
                        "email", emailPagador
                )
        );

        try {
            log.info(
                    "Enviando solicitação de Order Pix ao Mercado Pago. Pagamento ID: {}, valor: {}",
                    pagamentoId,
                    valor
            );

            Map<?, ?> resposta = mercadoPagoRestClient.post()
                    .uri("/v1/orders")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-Idempotency-Key", chaveIdempotencia)
                    .body(dadosOrder)
                    .retrieve()
                    .body(Map.class);

            log.info(
                    "Order Pix criada com sucesso no Mercado Pago. Pagamento ID: {}",
                    pagamentoId
            );

            return resposta;

        } catch (RestClientResponseException e) {
            log.error(
                    "Resposta de erro ao criar a Order Pix. Pagamento ID: {}, HTTP: {}",
                    pagamentoId,
                    e.getStatusCode()
            );

            // A Orders API pode ter criado a Order antes de devolver HTTP 402.
            if (e.getStatusCode().value() == 402) {
                var order = buscarOrderPix(pagamentoId, HorarioLocaSport.agoraUtc());
                if (order.isPresent()) return order.get();
            }
            throw new RestClientException("Não foi possível confirmar a criação da Order Pix.");

        } catch (RestClientException e) {
            log.error(
                    "Falha de comunicação com o Mercado Pago ao criar Order Pix. Pagamento ID: {}",
                    pagamentoId
            );

            throw new RestClientException("Falha de comunicação ao criar Order Pix.");
        }
    }

    public Optional<Map<?, ?>> buscarOrderPix(Long pagamentoId, LocalDateTime criadaEm) {
        var inicio = criadaEm.minusMinutes(5);
        var agora = HorarioLocaSport.agoraUtc();
        var limite = inicio.plusDays(29);
        var fim = agora.isBefore(limite) ? agora : limite;
        Map<?, ?> resposta = mercadoPagoRestClient.get()
                .uri(uri -> uri.path("/v1/orders")
                        .queryParam("begin_date", inicio.toInstant(ZoneOffset.UTC).toString())
                        .queryParam("end_date", fim.toInstant(ZoneOffset.UTC).toString())
                        .queryParam("external_reference", "locasport-pagamento-" + pagamentoId)
                        .queryParam("type", "online").queryParam("page", 1).queryParam("page_size", 2).build())
                .retrieve().body(Map.class);
        if (resposta == null || !(resposta.get("data") instanceof List<?> orders)) {
            throw new RestClientException("Busca de Order Pix sem resultado verificável.");
        }
        if (orders.isEmpty()) return Optional.empty();
        if (orders.size() != 1 || !(orders.getFirst() instanceof Map<?, ?> order)
                || !(order.get("id") instanceof String id) || id.isBlank()) {
            throw new RestClientException("A referência Pix não identifica uma única Order.");
        }
        return Optional.of(consultarOrder(id));
    }

    public Map<?, ?> criarOrderCartao(Long pagamentoId, BigDecimal taxa, Duration prazo) {
        try {
            String valor = taxa.setScale(2).toPlainString();
            String referencia = "locasport-pagamento-" + pagamentoId;
            // O checkout hospedado coleta o e-mail e os dados do cartão.
            // A exclusão de bank_transfer já cobre o Pix.
            Map<String, Object> order = Map.of(
                    "type", "online",
                    "processing_mode", "manual",
                    "capture_mode", "automatic",
                    "total_amount", valor,
                    "external_reference", referencia,
                    "expiration_time", prazo.toString(),
                    "items", List.of(Map.of("title", "Taxa de reserva LocaSport", "quantity", 1, "unit_price", valor)),
                    "config", Map.of("payment_method", Map.of(
                            "not_allowed_types", TIPOS_EXCLUIDOS_CHECKOUT_CREDITO,
                            "max_installments", 1))
            );
            return cliente(true).post().uri("/v1/orders")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-Idempotency-Key", chaveCartao(referencia))
                    .body(order).retrieve().body(Map.class);
        } catch (RestClientResponseException erro) {
            int http = erro.getStatusCode().value();
            ErroCheckout detalhe = identificarErroCheckout(erro);
            String referencia = erro.getResponseHeaders() == null ? null : erro.getResponseHeaders().getFirst("x-request-id");
            if (referencia == null || !referencia.matches("[a-zA-Z0-9_-]{1,80}")) referencia = "indisponível";
            log.warn("Falha ao iniciar cartão. Pagamento: {}, Mercado Pago HTTP: {}, código: {}, campo: {}, referência: {}",
                    pagamentoId, http, detalhe.codigo(), detalhe.campo(), referencia);
            String mensagem = http == 401 || http == 403
                    ? "O Mercado Pago não autorizou o checkout de cartão para a conta configurada."
                    : http >= 500 ? "O Mercado Pago está indisponível para iniciar o pagamento com cartão."
                    : "O Mercado Pago rejeitou a solicitação de checkout do cartão.";
            String campo = detalhe.campo() == null ? "" : ", campo " + detalhe.campo();
            throw new CheckoutCartaoException(mensagem + " (MP " + http + ", " + detalhe.codigo()
                    + campo + ", ref. " + referencia + ")");
        }
    }

    private static ErroCheckout identificarErroCheckout(RestClientResponseException erro) {
        try {
            var corpo = ERROS_JSON.readTree(erro.getResponseBodyAsString());
            if (corpo == null) return new ErroCheckout("sem_codigo", null);
            var primeiro = corpo.path("errors").path(0);
            String codigo = primeiro.path("code").asText("");
            if (codigo.isBlank()) codigo = corpo.path("error").asText("");
            if (!codigo.matches("[a-z][a-z0-9_]{0,59}")) codigo = "sem_codigo";

            var campo = CAMPO_CHECKOUT.matcher(primeiro.path("details").toString() + " "
                    + corpo.path("details") + " " + primeiro.path("message").asText("") + " "
                    + corpo.path("message").asText(""));
            return new ErroCheckout(codigo, campo.find() ? campo.group(1).replace('/', '.') : null);
        } catch (java.io.IOException e) {
            return new ErroCheckout("sem_codigo", null);
        }
    }

    private record ErroCheckout(String codigo, String campo) {}

    public static class CheckoutCartaoException extends RestClientException {
        public CheckoutCartaoException(String mensagem) {
            super(mensagem);
        }
    }

    public Map<?, ?> estornarOrder(String orderId) {
        return estornarOrder(orderId, false);
    }

    LocalDateTime consultarAprovacao(String referenciaPagamento, boolean checkoutPro, BigDecimal valor) {
        return consultarAprovacao(referenciaPagamento, checkoutPro, valor, false);
    }

    LocalDateTime consultarAprovacao(String referenciaPagamento, boolean checkoutPro, BigDecimal valor,
            boolean propagarFalhaTemporaria) {
        return consultarAprovacao(referenciaPagamento, checkoutPro, valor, propagarFalhaTemporaria, false);
    }

    LocalDateTime consultarAprovacaoParaOperacao(String referenciaPagamento, boolean checkoutPro, BigDecimal valor) {
        return consultarAprovacao(referenciaPagamento, checkoutPro, valor, true, true);
    }

    private LocalDateTime consultarAprovacao(String referenciaPagamento, boolean checkoutPro, BigDecimal valor,
            boolean propagarFalhaTemporaria, boolean propagarFalhaHttp) {
        if (!referenciaPagamento.matches("[0-9]{1,30}")) return null;
        try {
            Map<?, ?> pagamento = cliente(checkoutPro).get().uri("/v1/payments/{id}", referenciaPagamento)
                    .retrieve().body(Map.class);
            if (pagamento == null || !referenciaPagamento.equals(String.valueOf(pagamento.get("id")))
                    || !"approved".equals(pagamento.get("status")) || !"BRL".equals(pagamento.get("currency_id"))
                    || "true".equalsIgnoreCase(String.valueOf(pagamento.get("live_mode")))
                    || valor.compareTo(new BigDecimal(String.valueOf(pagamento.get("transaction_amount")))) != 0) {
                return null;
            }
            LocalDateTime aprovadaEm = HorarioLocaSport.emUtc(
                    OffsetDateTime.parse(String.valueOf(pagamento.get("date_approved"))).toInstant());
            return aprovadaEm.isAfter(HorarioLocaSport.agoraUtc()) ? null : aprovadaEm;
        } catch (RestClientResponseException erro) {
            if (propagarFalhaHttp || (propagarFalhaTemporaria && (erro.getStatusCode().is5xxServerError()
                    || erro.getStatusCode().value() == 429))) throw erro;
            return null;
        } catch (RestClientException erro) {
            if (propagarFalhaTemporaria) throw erro;
            return null;
        } catch (DateTimeParseException | NumberFormatException erro) {
            return null;
        }
    }

    public Map<?, ?> estornarOrder(String orderId, boolean checkoutPro) {
        try {
            return cliente(checkoutPro).post().uri("/v1/orders/{id}/refund", orderId)
                    .header("X-Idempotency-Key", chaveCartao("estornar-" + orderId))
                    .retrieve().body(Map.class);
        } catch (RestClientResponseException erro) {
            log.warn("Falha ao solicitar estorno. Mercado Pago HTTP: {}", erro.getStatusCode());
            throw new RestClientException("Não foi possível solicitar o estorno.", erro);
        }
    }

    public Map<?, ?> cancelarOrderCartao(String orderId) {
        return cancelarOrderCartao(orderId, false);
    }

    public Map<?, ?> cancelarOrderCartao(String orderId, boolean checkoutPro) {
        return cancelarOrderCartao(orderId, checkoutPro, true);
    }

    Map<?, ?> cancelarOrderCartao(String orderId, boolean checkoutPro, boolean consultarEmConflito) {
        try {
            return cliente(checkoutPro).post().uri("/v1/orders/{id}/cancel", orderId)
                    .header("X-Idempotency-Key", chaveCartao("cancelar-" + orderId))
                    .retrieve().body(Map.class);
        } catch (RestClientResponseException erro) {
            if (consultarEmConflito && erro.getStatusCode().value() == 409) return consultarOrder(orderId, checkoutPro);
            throw new RestClientException("Não foi possível cancelar a cobrança de cartão.", erro);
        }
    }

    private static String chaveCartao(String identificador) {
        return UUID.nameUUIDFromBytes(identificador.getBytes(StandardCharsets.UTF_8)).toString();
    }

    public Map<?, ?> consultarOrder(String orderId) {
        return consultarOrder(orderId, false);
    }

    public Map<?, ?> consultarOrder(String orderId, boolean checkoutPro) {

        if (orderId == null || orderId.isBlank()) {
            throw new IllegalArgumentException(
                    "O ID do pedido do Mercado Pago é obrigatório."
            );
        }

        try {
            return cliente(checkoutPro).get()
                    .uri("/v1/orders/{id}", orderId)
                    .retrieve()
                    .body(Map.class);

        } catch (RestClientResponseException e) {
            log.warn("Erro ao consultar Order no Mercado Pago. HTTP: {}", e.getStatusCode());
            throw new RestClientException("Não foi possível consultar a Order no Mercado Pago.", e);

        } catch (RestClientException e) {
            log.error(
                    "Falha de comunicação ao consultar Order no Mercado Pago."
            );

            throw new RestClientException("Falha de comunicação ao consultar a Order.", e);
        }
    }
}
