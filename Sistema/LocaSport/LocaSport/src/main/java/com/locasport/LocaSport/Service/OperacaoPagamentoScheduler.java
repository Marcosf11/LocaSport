package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.config.HorarioLocaSport;
import com.locasport.LocaSport.model.MetodoCartao;
import com.locasport.LocaSport.model.Pagamento;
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
    private final ReservaRepository reservas;
    private final PagamentoStatusRepository status;
    private final LogPagamentoRepository logs;
    private final CancelamentoService cancelamentos;

    public OperacaoPagamentoScheduler(JdbcTemplate banco, TransactionTemplate transacao,
            MercadoPagoService mercadoPago, PagamentoService pagamentos, PagamentoRepository repository,
            ReservaRepository reservas, PagamentoStatusRepository status, LogPagamentoRepository logs,
            CancelamentoService cancelamentos) {
        this.banco = banco;
        this.transacao = transacao;
        this.mercadoPago = mercadoPago;
        this.pagamentos = pagamentos;
        this.repository = repository;
        this.reservas = reservas;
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
                banco.update("UPDATE pagamento_operacao SET ultimo_erro = ? WHERE id = ? AND concluida = FALSE",
                        erro.getClass().getSimpleName(), id);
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
        if ("ESTORNAR".equals(tarefa.get("operacao"))) {
            transacao.executeWithoutResult(ignorado -> executarEstorno(id, orderId));
            return;
        }
        BigDecimal taxa = (BigDecimal) tarefa.get("valor_taxa");
        boolean checkoutPro = "1".equals(String.valueOf(tarefa.get("mercado_pago_checkout_pro")))
                || Boolean.TRUE.equals(tarefa.get("mercado_pago_checkout_pro"));
        Map<?, ?> order = checkoutPro ? mercadoPago.consultarOrder(orderId, true) : mercadoPago.consultarOrder(orderId);
        Object moeda = order.get("currency") == null ? order.get("currency_id") : order.get("currency");
        if (!orderId.equals(String.valueOf(order.get("id")))
                || "true".equalsIgnoreCase(String.valueOf(order.get("live_mode")))
                || (checkoutPro && !"BRL".equals(moeda))
                || !("locasport-pagamento-" + tarefa.get("pagamento_id")).equals(order.get("external_reference"))
                || new BigDecimal(String.valueOf(order.get("total_amount"))).compareTo(taxa) != 0) {
            throw new IllegalStateException("Order divergente do pagamento original.");
        }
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

    private void executarEstorno(Long id, String orderId) {
        Long reservaId = repository.buscarReservaPorOrder(orderId).orElseThrow();
        reservas.buscarPorIdComBloqueio(reservaId).orElseThrow();
        var pagamento = repository.bloquearPorOrder(orderId).orElseThrow();
        Boolean concluida = banco.queryForObject(
                "SELECT concluida FROM pagamento_operacao WHERE id = ? FOR UPDATE", Boolean.class, id);
        if (Boolean.TRUE.equals(concluida)) return;

        boolean checkoutPro = pagamento.isMercadoPagoCheckoutPro();
        BigDecimal taxa = pagamento.getValorTaxa();
        Map<?, ?> order = consultarOrderEstorno(orderId, checkoutPro);
        validarOrderEstorno(orderId, pagamento, order);
        BigDecimal estornado = valorEstornado(order);
        if (estornado.compareTo(taxa) == 0) {
            finalizar(id, orderId, true, order);
            return;
        }
        if (estornoEmProcessamento(order)) return;

        if (!"processed".equals(order.get("status")) || !"accredited".equals(order.get("status_detail"))) {
            throw new IllegalStateException("Order sem crédito confirmado para estorno.");
        }
        if (MetodoCartao.corresponde(pagamento.getMetodoPagamento())) {
            String tipo = MetodoCartao.valueOf(pagamento.getMetodoPagamento()).getTipoMercadoPago();
            if (!PagamentoService.validarTransacaoCartao(order, taxa, tipo, checkoutPro)
                    .equals(pagamento.getMercadoPagoPaymentId())) {
                throw new IllegalStateException("Transação divergente do pagamento original.");
            }
        } else {
            PagamentoService.validarPixAprovado(order, pagamento);
        }
        exigirSaldoIntegral(order, taxa, estornado);
        var aprovadaEm = pagamentos.consultarAprovacaoEfetiva(order, pagamento);
        var decisao = cancelamentos.decidirEstorno(pagamento, aprovadaEm, true);
        if (decisao != CancelamentoService.DecisaoEstorno.ESTORNAR) {
            throw new IllegalStateException("Estorno sem elegibilidade validada: " + decisao);
        }
        mercadoPago.estornarOrder(orderId, checkoutPro);

        Map<?, ?> reconciliada = consultarOrderEstorno(orderId, checkoutPro);
        validarOrderEstorno(orderId, pagamento, reconciliada);
        if (valorEstornado(reconciliada).compareTo(taxa) == 0) {
            finalizar(id, orderId, true, reconciliada);
        } else if (!estornoEmProcessamento(reconciliada)) {
            throw new IllegalStateException("Estorno integral ainda não confirmado.");
        }
    }

    private Map<?, ?> consultarOrderEstorno(String orderId, boolean checkoutPro) {
        return checkoutPro ? mercadoPago.consultarOrder(orderId, true) : mercadoPago.consultarOrder(orderId);
    }

    private void validarOrderEstorno(String orderId, Pagamento pagamento, Map<?, ?> order) {
        Object moeda = order.get("currency") == null ? order.get("currency_id") : order.get("currency");
        if (pagamento.isAprovacaoSimulada() || pagamento.getValorTaxa() == null
                || pagamento.getValorTaxa().signum() <= 0 || pagamento.getMercadoPagoPaymentId() == null
                || !orderId.equals(order.get("id")) || "true".equalsIgnoreCase(String.valueOf(order.get("live_mode")))
                || ((pagamento.isMercadoPagoCheckoutPro() || moeda != null) && !"BRL".equals(moeda))
                || !("locasport-pagamento-" + pagamento.getId()).equals(order.get("external_reference"))
                || decimal(order.get("total_amount")).compareTo(pagamento.getValorTaxa()) != 0
                || !(order.get("transactions") instanceof Map<?, ?> transacoes)
                || !(transacoes.get("payments") instanceof List<?> itens) || itens.size() != 1
                || !(itens.getFirst() instanceof Map<?, ?> item)
                || !pagamento.getMercadoPagoPaymentId().equals(item.get("id"))
                || estornos(order).stream().anyMatch(estorno -> !(estorno instanceof Map<?, ?> dados)
                        || !pagamento.getMercadoPagoPaymentId().equals(dados.get("transaction_id")))) {
            throw new IllegalStateException("Order divergente do pagamento original.");
        }
    }

    static void exigirSaldoIntegral(Map<?, ?> order, BigDecimal taxa, BigDecimal estornado) {
        var transacoes = (Map<?, ?>) order.get("transactions");
        var item = (Map<?, ?>) ((List<?>) transacoes.get("payments")).getFirst();
        Object pago = item.get("paid_amount") == null ? order.get("total_paid_amount") : item.get("paid_amount");
        Object devolvido = item.get("refunded_amount");
        if (decimal(pago).compareTo(taxa) != 0 || estornado.signum() != 0
                || (devolvido != null && decimal(devolvido).signum() != 0)) {
            throw new IllegalStateException("Saldo integral não comprovado. Revisar a Order antes de estornar.");
        }
    }

    private static BigDecimal decimal(Object valor) {
        return new BigDecimal(String.valueOf(valor));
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

    private BigDecimal valorEstornado(Map<?, ?> order) {
        var ids = new java.util.HashSet<String>();
        BigDecimal total = BigDecimal.ZERO;
        for (Object item : estornos(order)) {
            if (!(item instanceof Map<?, ?> estorno) || !"processed".equals(estorno.get("status"))) continue;
            BigDecimal valor = decimal(estorno.get("amount"));
            if (!(estorno.get("id") instanceof String id) || id.isBlank() || !ids.add(id) || valor.signum() <= 0) {
                throw new IllegalStateException("Histórico de estornos inconsistente.");
            }
            total = total.add(valor);
        }
        return total;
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
            if (!estorno && !cancelada && java.util.Objects.equals(anterior, RegistroLog.status(pagamento))) return;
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
}
