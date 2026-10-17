
package com.locasport.LocaSport.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
public class MercadoPagoService {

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

        return mercadoPagoRestClient.post()
                .uri("/v1/orders")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-Idempotency-Key", chaveIdempotencia)
                .body(dadosOrder)
                .retrieve()
                .body(Map.class);
    }
    
public Map<?, ?> consultarOrder(String orderId) {
    if (orderId == null || orderId.isBlank()) {
        throw new IllegalArgumentException(
                "O ID do pedido do Mercado Pago é obrigatório."
        );
    }

    return mercadoPagoRestClient.get()
            .uri("/v1/orders/{id}", orderId)
            .retrieve()
            .body(Map.class);
}

}
