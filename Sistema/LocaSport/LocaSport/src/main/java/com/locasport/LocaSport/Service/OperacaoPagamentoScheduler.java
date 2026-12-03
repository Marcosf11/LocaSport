package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.config.HorarioLocaSport;
import com.locasport.LocaSport.repository.*;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
public class OperacaoPagamentoScheduler {
    private final JdbcTemplate banco;
    private final TransactionTemplate transacao;
    private final MercadoPagoService mercadoPago;
    private final PagamentoService pagamentos;
    private final PagamentoRepository repository;
    private final PagamentoStatusRepository status;
    private final LogPagamentoRepository logs;
    private final CancelamentoService cancelamentos;

    public OperacaoPagamentoScheduler(JdbcTemplate banco, TransactionTemplate transacao,
            MercadoPagoService mercadoPago, PagamentoService pagamentos, PagamentoRepository repository,
            PagamentoStatusRepository status, LogPagamentoRepository logs, CancelamentoService cancelamentos) {
        this.banco = banco;
        this.transacao = transacao;
        this.mercadoPago = mercadoPago;
        this.pagamentos = pagamentos;
        this.repository = repository;
        this.status = status;
        this.logs = logs;
        this.cancelamentos = cancelamentos;
    }

    @Scheduled(fixedDelay = 30000)
    public void processar() {
        var fila = banco.queryForList("""
                SELECT id FROM pagamento_operacao WHERE concluida = FALSE
                AND proxima_tentativa <= UTC_TIMESTAMP() ORDER BY proxima_tentativa, id LIMIT 30
                """, Long.class);
        for (Long id : fila) {
            int assumiu = banco.update("""
                    UPDATE pagamento_operacao SET proxima_tentativa = UTC_TIMESTAMP() + INTERVAL 5 MINUTE,
                    tentativas = tentativas + 1 WHERE id = ? AND concluida = FALSE
                    AND proxima_tentativa <= UTC_TIMESTAMP()
                    """, id);
            if (assumiu == 0) continue;
            try {
                executar(id);
            } catch (RuntimeException erro) {
                banco.update("UPDATE pagamento_operacao SET ultimo_erro = ? WHERE id = ?",
                        erro.getClass().getSimpleName(), id);
                try {
                    registrarTentativa(id, "Falha", erro instanceof org.springframework.web.client.RestClientException
                            ? "FALHA_COMUNICACAO_PROVEDOR" : "FALHA_RECONCILIACAO");
                } catch (RuntimeException falhaNoLog) {
                    org.slf4j.LoggerFactory.getLogger(OperacaoPagamentoScheduler.class)
                            .warn("Não foi possível persistir a falha da operação de pagamento {}.", id);
                }
            }
        }
    }

    private void executar(Long id) {
        var tarefa = banco.queryForMap("""
                SELECT o.operacao, p.id AS pagamento_id, p.mercado_pago_order_id, p.valor_taxa,
                       p.mercado_pago_checkout_pro, p.mercado_pago_payment_id
                FROM pagamento_operacao o JOIN pagamento p ON p.id = o.pagamento_id WHERE o.id = ?
                """, id);
        String orderId = (String) tarefa.get("mercado_pago_order_id");
        if (orderId == null) throw new IllegalStateException("Pagamento sem Order.");
        BigDecimal taxa = (BigDecimal) tarefa.get("valor_taxa");
        boolean checkoutPro = "1".equals(String.valueOf(tarefa.get("mercado_pago_checkout_pro")))
                || Boolean.TRUE.equals(tarefa.get("mercado_pago_checkout_pro"));
        Map<?, ?> order = checkoutPro ? mercadoPago.consultarOrder(orderId, true) : mercadoPago.consultarOrder(orderId);
        Object moeda = order.get("currency") == null ? order.get("currency_id") : order.get("currency");
        if (!orderId.equals(String.valueOf(order.get("id")))
                || (checkoutPro ? !"BRL".equals(moeda) : "true".equalsIgnoreCase(String.valueOf(order.get("live_mode"))))
                || !("locasport-pagamento-" + tarefa.get("pagamento_id")).equals(order.get("external_reference"))
                || new BigDecimal(String.valueOf(order.get("total_amount"))).compareTo(taxa) != 0) {
            throw new IllegalStateException("Order divergente do pagamento original.");
        }
        if ("ESTORNAR".equals(tarefa.get("operacao"))) {
            if (!estornoConfirmado(order, taxa) && !estornoEmProcessamento(order)
                    && "processed".equals(order.get("status")) && "accredited".equals(order.get("status_detail"))) {
                if (checkoutPro) {
                    String paymentId = PagamentoService.validarTransacaoCartao(order, taxa, "credit_card", true);
                    if (!paymentId.equals(tarefa.get("mercado_pago_payment_id"))) {
                        throw new IllegalStateException("Transação divergente do pagamento original.");
                    }
                }
                order = mercadoPago.estornarOrder(orderId, checkoutPro);
            }
            if (orderId.equals(String.valueOf(order.get("id"))) && estornoConfirmado(order, taxa)) {
                finalizar(id, orderId, true, order);
            } else if (!estornoEmProcessamento(order)) {
                throw new IllegalStateException("Estorno integral ainda não confirmado.");
            } else {
                registrarTentativa(id, "Em processamento", null);
            }
        } else {
            if ("processed".equals(order.get("status")) && "accredited".equals(order.get("status_detail"))) {
                pagamentos.processarOrderMercadoPago(orderId);
                finalizar(id, orderId, false, order);
                return;
            }
            if (!encerrada(order)) order = mercadoPago.cancelarOrderCartao(orderId, checkoutPro);
            if (orderId.equals(String.valueOf(order.get("id"))) && encerrada(order)) {
                finalizar(id, orderId, false, order);
            }
        }
    }

    private boolean encerrada(Map<?, ?> order) {
        return List.of("canceled", "expired", "failed", "refunded").contains(String.valueOf(order.get("status")));
    }

    private List<?> estornos(Map<?, ?> order) {
        if (order.get("transactions") instanceof Map<?, ?> transacoes
                && transacoes.get("refunds") instanceof List<?> itens) return itens;
        return List.of();
    }

    private boolean estornoEmProcessamento(Map<?, ?> order) {
        return estornos(order).stream().anyMatch(item -> item instanceof Map<?, ?> estorno
                && "processing".equals(estorno.get("status")));
    }

    private boolean estornoConfirmado(Map<?, ?> order, BigDecimal taxa) {
        return valorEstornado(order).compareTo(taxa) == 0;
    }

    private BigDecimal valorEstornado(Map<?, ?> order) {
        return estornos(order).stream().filter(item -> item instanceof Map<?, ?>)
                .map(item -> (Map<?, ?>) item).filter(estorno -> "processed".equals(estorno.get("status")))
                .map(estorno -> new BigDecimal(String.valueOf(estorno.get("amount"))))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private void finalizar(Long id, String orderId, boolean estorno, Map<?, ?> order) {
        transacao.executeWithoutResult(ignorado -> {
            var pagamento = repository.bloquearPorOrder(orderId).orElseThrow();
            int atualizou = banco.update("UPDATE pagamento_operacao SET concluida = TRUE, ultimo_erro = NULL WHERE id = ? AND concluida = FALSE", id);
            if (atualizou == 0) return;
            String anterior = RegistroLog.status(pagamento);
            if (estorno) {
                pagamento.setDataEstorno(HorarioLocaSport.agoraUtc());
                pagamento.setStatus(status.findByDescricaoIgnoreCase("Estornado").orElseThrow());
                cancelamentos.notificarEstorno(pagamento, "EstornoConfirmado", "Estorno confirmado",
                        "O Mercado Pago confirmou a devolução da taxa da reserva #" + pagamento.getReserva().getId() + ".");
            } else if ("Pendente".equalsIgnoreCase(pagamento.getStatus().getDescricao())) {
                pagamento.setStatus(status.findByDescricaoIgnoreCase("Expirado").orElseThrow());
            }
            String statusExterno = String.valueOf(order.get("status"));
            boolean cancelada = "canceled".equals(statusExterno);
            Integer tentativa = banco.queryForObject("SELECT tentativas FROM pagamento_operacao WHERE id = ?",
                    Integer.class, id);
            var detalhes = RegistroLog.dados("operacaoId", id, "statusExterno", statusExterno,
                    "tentativa", tentativa, "novaTentativa", tentativa != null && tentativa > 1);
            if (estorno) {
                detalhes.put("valorEstornado", valorEstornado(order));
                detalhes.put("estornoIds", estornos(order).stream()
                        .filter(item -> item instanceof Map<?, ?>).map(item -> (Map<?, ?>) item)
                        .filter(item -> "processed".equals(item.get("status")) && item.get("id") != null)
                        .map(item -> RegistroLog.identificadorExterno(item.get("id")))
                        .filter(java.util.Objects::nonNull).toList());
            }
            String descricao = estorno ? "Estorno confirmado pelo Mercado Pago."
                    : cancelada ? "Cancelamento da cobrança confirmado pelo Mercado Pago."
                    : "Situação da cobrança reconciliada com o Mercado Pago.";
            logs.save(RegistroLog.logPagamento(pagamento, null, RegistroLog.sistema(RegistroLog.SISTEMA),
                    estorno ? "EstornoConfirmadoMercadoPago" : "CobrancaCanceladaReconciliada",
                    descricao, anterior, "Sucesso", detalhes));
        });
    }

    private void registrarTentativa(Long id, String resultado, String codigoErro) {
        transacao.executeWithoutResult(ignorado -> {
            var tarefa = banco.queryForMap("""
                    SELECT pagamento_id, operacao, tentativas FROM pagamento_operacao WHERE id = ?
                    """, id);
            var pagamento = repository.findById(((Number) tarefa.get("pagamento_id")).longValue()).orElseThrow();
            boolean estorno = "ESTORNAR".equals(tarefa.get("operacao"));
            boolean falhou = codigoErro != null;
            int tentativa = ((Number) tarefa.get("tentativas")).intValue();
            var detalhes = RegistroLog.dados("operacaoId", id, "tentativa", tentativa,
                    "novaTentativa", tentativa > 1, "codigoErro", codigoErro);
            if (estorno) detalhes.put("valorSolicitadoEstorno", pagamento.getValorTaxa());
            logs.save(RegistroLog.logPagamento(pagamento, null, RegistroLog.sistema(RegistroLog.SISTEMA),
                    estorno ? (falhou ? "EstornoFalhou" : "EstornoEmProcessamento") : "CancelamentoCobrancaFalhou",
                    estorno ? (falhou ? "Tentativa de estorno malsucedida." : "Estorno em processamento no Mercado Pago.")
                            : "Tentativa de cancelar a cobrança malsucedida.",
                    RegistroLog.status(pagamento), resultado, detalhes));
        });
    }
}
