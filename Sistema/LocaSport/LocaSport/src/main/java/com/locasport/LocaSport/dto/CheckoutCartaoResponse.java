package com.locasport.LocaSport.dto;

import com.locasport.LocaSport.model.Pagamento;
import java.math.BigDecimal;

public record CheckoutCartaoResponse(
        Long id, Long reservaId, String metodoPagamento, String mercadoPagoOrderId, String checkoutUrl,
        String statusPagamento, String statusReserva, BigDecimal valorTotal, BigDecimal percentualTaxa,
        BigDecimal valorTaxa, BigDecimal valorRestante
) {
    public static CheckoutCartaoResponse de(Pagamento pagamento, String checkoutUrl) {
        return new CheckoutCartaoResponse(pagamento.getId(), pagamento.getReserva().getId(),
                pagamento.getMetodoPagamento(), pagamento.getMercadoPagoOrderId(), checkoutUrl,
                pagamento.getStatus().getDescricao(), pagamento.getReserva().getStatus().getDescricao(),
                pagamento.getValorTotal(), pagamento.getPercentualTaxa(),
                pagamento.getValorTaxa(), pagamento.getValorRestante());
    }
}
