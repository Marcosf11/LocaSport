package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.config.HorarioLocaSport;
import com.locasport.LocaSport.model.MetodoCartao;
import com.locasport.LocaSport.model.Pagamento;
import com.locasport.LocaSport.model.Reserva;
import com.locasport.LocaSport.repository.*;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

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
    private final int maxTentativas;
    private final int backoffInicial;
    private final int backoffMaximo;

    private enum Falha { TEMPORARIA, PERMANENTE, DESCONHECIDA }

    private static final class ResultadoDesconhecido extends RuntimeException {
        ResultadoDesconhecido() {}

        ResultadoDesconhecido(RestClientException causa) {
            super(causa);
        }
    }

    public OperacaoPagamentoScheduler(JdbcTemplate banco, TransactionTemplate transacao,
            MercadoPagoService mercadoPago, PagamentoService pagamentos, PagamentoRepository repository,
            ReservaRepository reservas, PagamentoStatusRepository status, LogPagamentoRepository logs,
            CancelamentoService cancelamentos,
            @Value("${pagamentos.operacoes.max-tentativas:5}") int maxTentativas,
            @Value("${pagamentos.operacoes.backoff-inicial-segundos:60}") int backoffInicial,
            @Value("${pagamentos.operacoes.backoff-maximo-segundos:3600}") int backoffMaximo) {
        if (maxTentativas < 1 || backoffInicial < 1 || backoffMaximo < backoffInicial) {
            throw new IllegalArgumentException("Configuração inválida de tentativas de operações de pagamento.");
        }
        this.banco = banco;
        this.transacao = transacao;
        this.mercadoPago = mercadoPago;
        this.pagamentos = pagamentos;
        this.repository = repository;
        this.reservas = reservas;
        this.status = status;
        this.logs = logs;
        this.cancelamentos = cancelamentos;
        this.maxTentativas = maxTentativas;
        this.backoffInicial = backoffInicial;
        this.backoffMaximo = backoffMaximo;
    }

    @Scheduled(fixedDelay = 30000)
    public void processar() {
        var fila = banco.queryForList("""
                SELECT id, tentativas FROM pagamento_operacao WHERE concluida = FALSE
                AND tentativas < ? AND (ultimo_erro IS NULL OR ultimo_erro NOT LIKE 'REVISAO:%')
                AND proxima_tentativa <= UTC_TIMESTAMP() ORDER BY proxima_tentativa, id LIMIT 30
                """, maxTentativas);
        for (var tarefa : fila) {
            long id = ((Number) tarefa.get("id")).longValue();
            int anteriores = ((Number) tarefa.get("tentativas")).intValue();
            if (anteriores >= maxTentativas) continue;
            int assumiu = banco.update("""
                    UPDATE pagamento_operacao SET proxima_tentativa = UTC_TIMESTAMP() + INTERVAL 5 MINUTE,
                    tentativas = tentativas + 1 WHERE id = ? AND concluida = FALSE
                    AND tentativas = ? AND tentativas < ?
                    AND (ultimo_erro IS NULL OR ultimo_erro NOT LIKE 'REVISAO:%')
                    AND proxima_tentativa <= UTC_TIMESTAMP()
                    """, id, anteriores, maxTentativas);
            if (assumiu == 0) continue;
            int tentativa = anteriores + 1;
            try {
                executar(id, tentativa);
            } catch (RuntimeException erro) {
                registrarFalha(id, tentativa, erro);
            }
        }
    }

    private void registrarFalha(long id, int tentativa, RuntimeException erro) {
        RestClientResponseException http = respostaHttp(erro);
        Falha falha = classificar(erro, http);
        String motivo = falha.name() + (http == null ? "" : ":HTTP_" + http.getStatusCode().value());
        if (falha == Falha.PERMANENTE || tentativa >= maxTentativas) {
            banco.update("""
                    UPDATE pagamento_operacao SET ultimo_erro = ?
                    WHERE id = ? AND concluida = FALSE AND tentativas = ?
                    """, "REVISAO:" + motivo, id, tentativa);
            return;
        }
        long espera = Math.max(backoff(tentativa), retryAfter(http, Instant.now()));
        banco.update("""
                UPDATE pagamento_operacao SET ultimo_erro = ?,
                    proxima_tentativa = TIMESTAMPADD(SECOND, ?, UTC_TIMESTAMP())
                WHERE id = ? AND concluida = FALSE AND tentativas = ?
                """, motivo, espera, id, tentativa);
    }

    private long backoff(int tentativa) {
        long espera = backoffInicial;
        for (int i = 1; i < tentativa && espera < backoffMaximo; i++) {
            espera = Math.min(espera * 2, backoffMaximo);
        }
        return espera;
    }

    private static RestClientResponseException respostaHttp(Throwable erro) {
        for (Throwable causa = erro; causa != null; causa = causa.getCause()) {
            if (causa instanceof RestClientResponseException http) return http;
        }
        return null;
    }

    private static Falha classificar(RuntimeException erro, RestClientResponseException http) {
        if (http != null) {
            int codigo = http.getStatusCode().value();
            if (codigo == 423 || codigo == 425 || codigo == 429) return Falha.TEMPORARIA;
            if (codigo == 408 || codigo == 409 || http.getStatusCode().is5xxServerError()) {
                return erro instanceof ResultadoDesconhecido ? Falha.DESCONHECIDA : Falha.TEMPORARIA;
            }
            if (http.getStatusCode().is4xxClientError()) return Falha.PERMANENTE;
        }
        if (erro instanceof RestClientException || erro instanceof DataAccessException) return Falha.TEMPORARIA;
        if (erro instanceof IllegalStateException || erro instanceof IllegalArgumentException
                || erro instanceof NoSuchElementException) return Falha.PERMANENTE;
        return Falha.DESCONHECIDA;
    }

    static long retryAfter(RestClientResponseException http, Instant agora) {
        if (http == null || http.getResponseHeaders() == null) return 0;
        String valor = http.getResponseHeaders().getFirst(HttpHeaders.RETRY_AFTER);
        if (valor == null || valor.isBlank()) return 0;
        valor = valor.strip();
        try {
            return Math.max(0, Long.parseLong(valor));
        } catch (NumberFormatException ignorada) {
            try {
                var espera = Duration.between(agora, ZonedDateTime.parse(valor,
                        DateTimeFormatter.RFC_1123_DATE_TIME).toInstant());
                return espera.isNegative() ? 0 : espera.toSeconds() + (espera.getNano() == 0 ? 0 : 1);
            } catch (DateTimeParseException invalida) {
                return 0;
            }
        }
    }

    private void executar(Long id, int tentativa) {
        var tarefa = banco.queryForMap("""
                SELECT o.operacao, p.mercado_pago_order_id
                FROM pagamento_operacao o JOIN pagamento p ON p.id = o.pagamento_id WHERE o.id = ?
                """, id);
        String orderId = (String) tarefa.get("mercado_pago_order_id");
        if (orderId == null) throw new IllegalStateException("Pagamento sem Order.");
        transacao.executeWithoutResult(ignorado -> {
            Long reservaId = repository.buscarReservaPorOrder(orderId).orElseThrow();
            var reserva = reservas.buscarPorIdComBloqueio(reservaId).orElseThrow();
            var pagamento = repository.bloquearPorOrder(orderId).orElseThrow();
            var operacao = banco.queryForMap("""
                    SELECT concluida, tentativas FROM pagamento_operacao WHERE id = ? FOR UPDATE
                    """, id);
            if (Boolean.TRUE.equals(operacao.get("concluida"))
                    || ((Number) operacao.get("tentativas")).intValue() != tentativa) return;
            switch (String.valueOf(tarefa.get("operacao"))) {
                case "ESTORNAR" -> executarEstorno(id, orderId, pagamento);
                case "CANCELAR" -> executarCancelamento(id, orderId, pagamento, reserva);
                default -> throw new IllegalStateException("Operação de pagamento desconhecida.");
            }
        });
    }

    private void executarCancelamento(Long id, String orderId, Pagamento pagamento, Reserva reserva) {
        boolean checkoutPro = pagamento.isMercadoPagoCheckoutPro();
        Map<?, ?> order = consultarOrderEstorno(orderId, checkoutPro);
        if (reconciliarCancelamento(id, orderId, pagamento, reserva, order)) return;
        if (!"Aprovado".equalsIgnoreCase(RegistroLog.status(pagamento))
                && List.of("created", "action_required", "processing", "failed").contains(String.valueOf(order.get("status")))) {
            enviarAoProvedor(() -> mercadoPago.cancelarOrderCartao(orderId, checkoutPro, false));
            order = consultarAposEnvio(orderId, checkoutPro);
            if (reconciliarCancelamento(id, orderId, pagamento, reserva, order)) return;
        }
        throw new ResultadoDesconhecido();
    }

    private boolean reconciliarCancelamento(Long id, String orderId, Pagamento pagamento, Reserva reserva,
            Map<?, ?> order) {
        Object moeda = order.get("currency") == null ? order.get("currency_id") : order.get("currency");
        if (!orderId.equals(order.get("id"))
                || "true".equalsIgnoreCase(String.valueOf(order.get("live_mode")))
                || (moeda != null && !"BRL".equals(moeda))
                || !("locasport-pagamento-" + pagamento.getId()).equals(order.get("external_reference"))
                || decimal(order.get("total_amount")).compareTo(pagamento.getValorTaxa()) != 0) {
            throw new IllegalStateException("Order divergente do pagamento original.");
        }
        if (PagamentoService.orderAprovada(order) || PagamentoService.orderEncerradaSemPagamento(order)) {
            pagamentos.reconciliarOrderConsultada(pagamento, reserva, order, null,
                    RegistroLog.sistema(RegistroLog.SISTEMA), pagamentos.agoraUtc());
            finalizar(id, orderId, false, order);
            return true;
        }
        if ("refunded".equals(order.get("status"))) {
            validarOrderEstorno(orderId, pagamento, order);
            if (valorEstornado(order).compareTo(pagamento.getValorTaxa()) == 0) {
                finalizar(id, orderId, true, order);
                return true;
            }
        }
        return false;
    }

    private void executarEstorno(Long id, String orderId, Pagamento pagamento) {
        boolean checkoutPro = pagamento.isMercadoPagoCheckoutPro();
        BigDecimal taxa = pagamento.getValorTaxa();
        Map<?, ?> order = consultarOrderEstorno(orderId, checkoutPro);
        validarOrderEstorno(orderId, pagamento, order);
        BigDecimal estornado = valorEstornado(order);
        if (estornado.compareTo(taxa) == 0) {
            finalizar(id, orderId, true, order);
            return;
        }
        if (estornoEmProcessamento(order)) throw new ResultadoDesconhecido();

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
        var aprovadaEm = pagamentos.consultarAprovacaoEfetiva(order, pagamento, true);
        Object moeda = order.get("currency") == null ? order.get("currency_id") : order.get("currency");
        var decisao = cancelamentos.decidirEstorno(pagamento, aprovadaEm, true,
                "BRL".equals(moeda) || aprovadaEm != null);
        if (decisao != CancelamentoService.DecisaoEstorno.ESTORNAR) {
            throw new IllegalStateException("Estorno sem elegibilidade validada: " + decisao);
        }
        enviarAoProvedor(() -> mercadoPago.estornarOrder(orderId, checkoutPro));

        Map<?, ?> reconciliada = consultarAposEnvio(orderId, checkoutPro);
        validarOrderEstorno(orderId, pagamento, reconciliada);
        if (valorEstornado(reconciliada).compareTo(taxa) == 0) {
            finalizar(id, orderId, true, reconciliada);
        } else {
            throw new ResultadoDesconhecido();
        }
    }

    private void enviarAoProvedor(Runnable envio) {
        try {
            envio.run();
        } catch (RestClientException erro) {
            throw new ResultadoDesconhecido(erro);
        }
    }

    private Map<?, ?> consultarAposEnvio(String orderId, boolean checkoutPro) {
        try {
            return consultarOrderEstorno(orderId, checkoutPro);
        } catch (RestClientException erro) {
            throw new ResultadoDesconhecido(erro);
        }
    }

    private Map<?, ?> consultarOrderEstorno(String orderId, boolean checkoutPro) {
        Map<?, ?> order = checkoutPro ? mercadoPago.consultarOrder(orderId, true) : mercadoPago.consultarOrder(orderId);
        if (order == null) throw new RestClientException("Order não retornada pelo Mercado Pago.");
        return order;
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
                if (pagamento.getDataEstorno() != null) return;
                pagamento.setDataEstorno(HorarioLocaSport.agoraUtc());
                pagamento.setStatus(status.findByDescricaoIgnoreCase("Estornado").orElseThrow());
                cancelamentos.notificarEstorno(pagamento, "EstornoConfirmado", "Estorno confirmado",
                        "O Mercado Pago confirmou a devolução da taxa da reserva #" + pagamento.getReserva().getId() + ".");
            } else if (PagamentoService.orderEncerradaSemPagamento(order)
                    && "Pendente".equalsIgnoreCase(RegistroLog.status(pagamento))) {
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
