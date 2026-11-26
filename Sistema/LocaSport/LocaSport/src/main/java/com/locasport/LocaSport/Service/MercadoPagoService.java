
package com.locasport.LocaSport.Service;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.TreeSet;
import java.util.Set;
import java.util.UUID;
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
        Set<String> tiposExcluidos = new TreeSet<>(Set.of("wallet", "account_money"));
        boolean disponivel = false;
        try {
            List<?> meios = mercadoPagoRestClient.get().uri("/v1/payment_methods").retrieve().body(List.class);
            if (meios == null) throw new RestClientException("Lista de meios de pagamento indisponível.");
            for (Object item : meios) {
                if (!(item instanceof Map<?, ?> meio) || !(meio.get("payment_type_id") instanceof String tipoMeio)) {
                    continue;
                }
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
            Map<String, Object> order = Map.of(
                    "type", "online",
                    "processing_mode", "manual",
                    "capture_mode", "automatic",
                    "total_amount", valor,
                    "external_reference", referencia,
                    "expiration_time", prazo.toString(),
                    "payer", Map.of("email", email),
                    "items", List.of(Map.of("title", "Taxa de reserva LocaSport", "quantity", 1, "unit_price", valor)),
                    "config", Map.of("payment_method", Map.of("not_allowed_types", tiposExcluidos,
                            "not_allowed_ids", List.of("pix"), "max_installments", 1))
            );
            return mercadoPagoRestClient.post().uri("/v1/orders")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-Idempotency-Key", chaveCartao(referencia))
                    .body(order).retrieve().body(Map.class);
        } catch (RestClientResponseException erro) {
            log.warn("Mercado Pago recusou a Order de cartão. Pagamento ID: {}, HTTP: {}", pagamentoId, erro.getStatusCode());
            throw new RestClientException("Não foi possível iniciar o checkout de cartão.");
        }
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
