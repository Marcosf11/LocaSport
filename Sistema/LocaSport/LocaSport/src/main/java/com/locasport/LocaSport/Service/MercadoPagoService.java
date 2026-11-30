
package com.locasport.LocaSport.Service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.HashMap;
import java.time.Duration;
import java.util.TreeSet;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.nio.charset.StandardCharsets;
import com.locasport.LocaSport.model.MetodoCartao;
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
    private static final Pattern CAMPO_CHECKOUT = Pattern.compile(
            "(?<![a-zA-Z0-9_])(expiration_time|not_allowed_types|not_allowed_ids|max_installments|"
                    + "capture_mode|processing_mode|external_reference|total_amount|unit_price|quantity|"
                    + "payer[./]email|email)(?![a-zA-Z0-9_])");

    private final RestClient mercadoPagoRestClient;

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
                    "Mercado Pago recusou a criação da Order Pix. Pagamento ID: {}, HTTP: {}, resposta: {}",
                    pagamentoId,
                    e.getStatusCode(),
                    e.getResponseBodyAsString(),
                    e
            );

            throw e;

        } catch (RestClientException e) {
            log.error(
                    "Falha de comunicação com o Mercado Pago ao criar Order Pix. Pagamento ID: {}",
                    pagamentoId,
                    e
            );

            throw e;
        }
    }

    public Map<?, ?> criarOrderCartao(Long pagamentoId, BigDecimal taxa, String email,
            MetodoCartao metodo, Duration prazo) {
        String tipo = metodo.getTipoMercadoPago();
        Set<String> tiposExcluidos = new TreeSet<>(Set.of("wallet", "account_money", "bank_transfer"));
        boolean pixListado = false;
        String etapa = "meios de pagamento";
        boolean disponivel = false;
        try {
            List<?> meios = mercadoPagoRestClient.get().uri("/v1/payment_methods").retrieve().body(List.class);
            if (meios == null) throw new RestClientException("Lista de meios de pagamento indisponível.");
            for (Object item : meios) {
                if (!(item instanceof Map<?, ?> meio) || !(meio.get("payment_type_id") instanceof String tipoMeio)) {
                    continue;
                }
                pixListado |= "pix".equals(meio.get("id"));
                if (tipo.equals(tipoMeio)) {
                    disponivel |= "active".equals(meio.get("status"));
                } else {
                    tiposExcluidos.add("digital_wallet".equals(tipoMeio) ? "wallet" : tipoMeio);
                }
            }
            if (!disponivel) {
                throw new IllegalArgumentException("Este tipo de cartão está indisponível para a conta do Mercado Pago.");
            }

            String valor = taxa.setScale(2).toPlainString();
            String referencia = "locasport-pagamento-" + pagamentoId;
            Map<String, Object> restricoes = new HashMap<>();
            restricoes.put("not_allowed_types", tiposExcluidos);
            restricoes.put("max_installments", 1);
            if (pixListado) restricoes.put("not_allowed_ids", List.of("pix"));

            Map<String, Object> order = Map.of(
                    "type", "online",
                    "processing_mode", "manual",
                    "capture_mode", "automatic",
                    "total_amount", valor,
                    "external_reference", referencia,
                    "expiration_time", prazo.toString(),
                    "payer", Map.of("email", email),
                    "items", List.of(Map.of("title", "Taxa de reserva LocaSport", "quantity", 1, "unit_price", valor)),
                    "config", Map.of("payment_method", restricoes)
            );
            etapa = "criação da order";
            return mercadoPagoRestClient.post().uri("/v1/orders")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-Idempotency-Key", chaveCartao(referencia))
                    .body(order).retrieve().body(Map.class);
        } catch (RestClientResponseException erro) {
            int http = erro.getStatusCode().value();
            ErroCheckout detalhe = identificarErroCheckout(erro);
            String referencia = erro.getResponseHeaders() == null ? null : erro.getResponseHeaders().getFirst("x-request-id");
            if (referencia == null || !referencia.matches("[a-zA-Z0-9_-]{1,80}")) referencia = "indisponível";
            log.warn("Falha ao iniciar cartão. Etapa: {}, pagamento: {}, Mercado Pago HTTP: {}, código: {}, campo: {}, referência: {}",
                    etapa, pagamentoId, http, detalhe.codigo(), detalhe.campo(), referencia);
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
        return mercadoPagoRestClient.post().uri("/v1/orders/{id}/refund", orderId)
                .header("X-Idempotency-Key", chaveCartao("estornar-" + orderId))
                .retrieve().body(Map.class);
    }

    public Map<?, ?> cancelarOrderCartao(String orderId) {
        try {
            return mercadoPagoRestClient.post().uri("/v1/orders/{id}/cancel", orderId)
                    .header("X-Idempotency-Key", chaveCartao("cancelar-" + orderId))
                    .retrieve().body(Map.class);
        } catch (RestClientResponseException erro) {
            if (erro.getStatusCode().value() == 409) return consultarOrder(orderId);
            throw new RestClientException("Não foi possível cancelar a cobrança de cartão.");
        }
    }

    private static String chaveCartao(String identificador) {
        return UUID.nameUUIDFromBytes(identificador.getBytes(StandardCharsets.UTF_8)).toString();
    }

    public Map<?, ?> consultarOrder(String orderId) {

        if (orderId == null || orderId.isBlank()) {
            throw new IllegalArgumentException(
                    "O ID do pedido do Mercado Pago é obrigatório."
            );
        }

        try {
            return mercadoPagoRestClient.get()
                    .uri("/v1/orders/{id}", orderId)
                    .retrieve()
                    .body(Map.class);

        } catch (RestClientResponseException e) {
            log.warn("Erro ao consultar Order no Mercado Pago. HTTP: {}", e.getStatusCode());
            throw new RestClientException("Não foi possível consultar a Order no Mercado Pago.");

        } catch (RestClientException e) {
            log.error(
                    "Falha de comunicação ao consultar Order no Mercado Pago.",
                    e
            );

            throw e;
        }
    }
}
