package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.model.*;
import com.locasport.LocaSport.repository.*;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import java.sql.ResultSet;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PagamentoExpiracaoTest {
    private static final LocalDateTime PRAZO = LocalDateTime.parse("2026-11-26T17:39:00");
    private static final BigDecimal TAXA = new BigDecimal("15.00");
    private static final String ORDER = "ORD-10";
    private static final String TRANSACAO = "PAY-10";

    private final ReservaRepository reservas = mock(ReservaRepository.class);
    private final ReservaStatusRepository statusReserva = mock(ReservaStatusRepository.class);
    private final PagamentoRepository pagamentos = mock(PagamentoRepository.class);
    private final PagamentoStatusRepository statusPagamento = mock(PagamentoStatusRepository.class);
    private final LogReservaRepository logsReserva = mock(LogReservaRepository.class);
    private final LogPagamentoRepository logsPagamento = mock(LogPagamentoRepository.class);
    private final MercadoPagoService mercadoPago = mock(MercadoPagoService.class);
    private final JdbcTemplate banco = mock(JdbcTemplate.class);
    private final TransactionTemplate transacao = mock(TransactionTemplate.class);
    private final Clock relogio = mock(Clock.class);
    private final CancelamentoService cancelamentos = spy(new CancelamentoService(reservas, statusReserva, pagamentos,
            logsReserva, logsPagamento, banco, relogio));
    private final PagamentoService servico = new PagamentoService(pagamentos, logsPagamento,
            statusPagamento, reservas, statusReserva, logsReserva, mercadoPago);
    private final ReservaService servicoReservas = new ReservaService(reservas, logsReserva, null, null,
            statusReserva, null, pagamentos, logsPagamento, null, relogio, cancelamentos);
    private final ReservaExpiracaoScheduler scheduler = new ReservaExpiracaoScheduler(servicoReservas, servico);
    private final OperacaoPagamentoScheduler operacoes = new OperacaoPagamentoScheduler(banco, transacao,
            mercadoPago, servico, pagamentos, reservas, statusPagamento, logsPagamento, cancelamentos,
            5, 60, 3600);
    private final Reserva reserva = new Reserva();
    private final Pagamento pagamento = new Pagamento();
    private final Usuario cliente = new Usuario();

    @BeforeEach
    void preparar() {
        observarEm(PRAZO.plusMinutes(1));
        ReflectionTestUtils.setField(servico, "cancelamentos", cancelamentos);
        ReflectionTestUtils.setField(servico, "relogio", relogio);
        ReflectionTestUtils.setField(servico, "transacao", transacao);
        ReflectionTestUtils.setField(servicoReservas, "conciliacaoPagamentos", servico);
        ReflectionTestUtils.setField(servicoReservas, "transacao", transacao);
        doAnswer(chamada -> {
            chamada.<Consumer<TransactionStatus>>getArgument(0).accept(mock(TransactionStatus.class));
            return null;
        }).when(transacao).executeWithoutResult(any());
        doNothing().when(cancelamentos).notificarConfirmacao(any(), anyBoolean());

        cliente.setId(1L);
        var quadra = new Quadra();
        quadra.setId(3L);
        reserva.setQuadra(quadra);
        reserva.setData(PRAZO.toLocalDate().plusDays(1));
        reserva.setHora_Inicio(PRAZO.toLocalTime());
        reserva.setId(5L);
        reserva.setUsuario(cliente);
        reserva.setStatus(estadoReserva("Pendente"));
        reserva.setDataExpiracao(PRAZO);
        pagamento.setId(10L);
        pagamento.setReserva(reserva);
        pagamento.setStatus(estadoPagamento("Pendente"));
        pagamento.setMetodoPagamento("PIX");
        pagamento.setDataCriacao(PRAZO.minusMinutes(10));
        pagamento.setValorTaxa(TAXA);
        pagamento.setMercadoPagoOrderId(ORDER);
        pagamento.setMercadoPagoPaymentId(TRANSACAO);

        when(reservas.buscarPorIdComBloqueio(5L)).thenReturn(Optional.of(reserva));
        when(pagamentos.buscarReservaPorOrder(ORDER)).thenReturn(Optional.of(5L));
        when(pagamentos.buscarReservaPorPagamento(10L)).thenReturn(Optional.of(5L));
        when(pagamentos.bloquearPorOrder(ORDER)).thenReturn(Optional.of(pagamento));
        when(pagamentos.bloquearPorId(10L)).thenReturn(Optional.of(pagamento));
        when(pagamentos.save(pagamento)).thenReturn(pagamento);
        when(statusReserva.findByDescricaoIgnoreCase(anyString())).thenAnswer(c -> Optional.of(estadoReserva(c.getArgument(0))));
        when(statusPagamento.findByDescricaoIgnoreCase(anyString())).thenAnswer(c -> Optional.of(estadoPagamento(c.getArgument(0))));
    }

    @ParameterizedTest
    @CsvSource({"false,-1,-2", "true,-1,-2", "false,60,-2", "true,60,-2"})
    void creditoNoPrazoConfirmaMesmoComEntregaAtrasada(boolean cartao, int observado, int aprovado) {
        observarEm(PRAZO.plusSeconds(observado));
        aprovar(cartao, PRAZO.plusSeconds(aprovado));

        servico.processarOrderMercadoPago(ORDER, cartao);

        assertEquals("Confirmada", RegistroLog.status(reserva));
        assertEquals(PRAZO.plusSeconds(aprovado), pagamento.getDataConfirmacao());
        verify(cancelamentos).notificarConfirmacao(reserva, false);
        verificarEstorno(0);
    }

    @ParameterizedTest
    @CsvSource({"false,0,0", "false,1,1", "true,1,1"})
    void vencimentoExclusivoERepeticaoIdempotente(boolean cartao, int atraso, int estornos) {
        aprovar(cartao, PRAZO.plusSeconds(atraso));

        servico.processarOrderMercadoPago(ORDER, cartao);
        servico.processarOrderMercadoPago(ORDER, cartao);

        assertEquals("Pendente", RegistroLog.status(reserva));
        assertEquals("Aprovado", RegistroLog.status(pagamento));
        assertEquals(PRAZO.plusSeconds(atraso), pagamento.getDataConfirmacao());
        verificarEstorno(estornos);
        verify(cancelamentos, never()).notificarConfirmacao(any(), anyBoolean());
        verify(pagamentos).save(pagamento);
        if (atraso == 0) verificarRevisao();
    }

    @ParameterizedTest
    @CsvSource({"false", "true"})
    void prazoDaCobrancaPodeVencerAntesDaReserva(boolean cartao) {
        pagamento.setDataExpiracao(PRAZO.minusMinutes(2));
        aprovar(cartao, PRAZO.minusMinutes(1));

        servico.processarOrderMercadoPago(ORDER, cartao);

        assertEquals("Pendente", RegistroLog.status(reserva));
        verificarEstorno(1);
    }

    @Test
    void schedulerConciliaCreditoNoPrazoAntesDeLiberarHorario() {
        prepararExpiracao();
        aprovar(false, PRAZO.minusSeconds(1));

        scheduler.verificarReservasExpiradas();
        servico.processarOrderMercadoPago(ORDER, false);

        assertEquals("Confirmada", RegistroLog.status(reserva));
        verify(logsReserva, never()).save(argThat(log -> "ExpiracaoAutomatica".equals(log.getAcao())));
        verify(cancelamentos).notificarConfirmacao(reserva, false);
        var ordem = inOrder(reservas, pagamentos, mercadoPago);
        ordem.verify(mercadoPago).consultarOrder(ORDER);
        ordem.verify(reservas).buscarPorIdComBloqueio(5L);
        ordem.verify(pagamentos).bloquearPorId(10L);
    }

    @ParameterizedTest
    @CsvSource({"-1", "1"})
    void creditoAposLiberacaoNaoReabreReservaNemMudaReservaSubstituta(int instanteCredito) {
        prepararExpiracao();
        when(mercadoPago.consultarOrder(ORDER)).thenAnswer(c -> order(false, "action_required", "waiting_transfer"));

        scheduler.verificarReservasExpiradas();
        assertEquals("Cancelada", RegistroLog.status(reserva));
        assertEquals("Pendente", RegistroLog.status(pagamento));

        // Simula a ocupação do mesmo horário após a liberação.
        var substituta = new Reserva();
        substituta.setId(6L);
        var outroCliente = new Usuario();
        outroCliente.setId(2L);
        substituta.setUsuario(outroCliente);
        substituta.setStatus(estadoReserva("Confirmada"));
        substituta.setQuadra(reserva.getQuadra());
        substituta.setData(reserva.getData());
        substituta.setHora_Inicio(reserva.getHora_Inicio());
        aprovar(false, PRAZO.plusSeconds(instanteCredito));
        servico.processarOrderMercadoPago(ORDER, false);

        assertEquals("Cancelada", RegistroLog.status(reserva));
        assertEquals("Confirmada", RegistroLog.status(substituta));
        verify(reservas, never()).save(substituta);
        verify(reservas, times(1)).save(any());
        verificarEstorno(1);
        verify(cancelamentos, never()).notificarConfirmacao(any(), anyBoolean());
    }

    @ParameterizedTest
    @CsvSource({"CLIENTE,false,0", "ADMINISTRADOR,true,1"})
    void aprovacaoAnteriorAoCancelamentoSeguePoliticaRegistrada(String origem, boolean direito, int estornos) throws Exception {
        reserva.setStatus(estadoReserva("Cancelada"));
        ResultSet linha = mock(ResultSet.class);
        when(linha.getObject("data_hora", LocalDateTime.class)).thenReturn(PRAZO);
        when(linha.getString("origem")).thenReturn(origem);
        when(linha.getObject("direito_estorno", Boolean.class)).thenReturn(direito);
        when(linha.getBigDecimal("valor_retido")).thenReturn(BigDecimal.ZERO);
        when(banco.query(contains("FROM reserva_cancelamento"), any(RowMapper.class), eq(5L)))
                .thenAnswer(c -> List.of(c.<RowMapper<?>>getArgument(1).mapRow(linha, 0)));
        aprovar(false, PRAZO.minusSeconds(1));

        servico.processarOrderMercadoPago(ORDER, false);

        assertEquals("Cancelada", RegistroLog.status(reserva));
        verificarEstorno(estornos);
        verify(banco, times(direito ? 0 : 1)).update(contains("SET valor_retido"), eq(TAXA), eq(5L));
    }

    @Test
    void excedenteEmReservaExpiradaUsaVinculoDaQuitacaoOriginal() {
        reserva.setStatus(estadoReserva("Cancelada"));
        var titular = new Pagamento();
        titular.setId(11L);
        titular.setStatus(estadoPagamento("Aprovado"));
        titular.setValorTaxa(TAXA);
        titular.setMercadoPagoOrderId("ORD-TITULAR");
        titular.setMercadoPagoPaymentId("PAY-TITULAR");
        when(pagamentos.buscarQuitacoesComBloqueio(5L)).thenReturn(List.of(11L));
        when(pagamentos.bloquearPorId(11L)).thenReturn(Optional.of(titular));
        aprovar(false, PRAZO.plusSeconds(1));

        servico.processarOrderMercadoPago(ORDER);

        assertEquals("Cancelada", RegistroLog.status(reserva));
        assertEquals("Aprovado", RegistroLog.status(titular));
        verify(logsPagamento).save(argThat(log -> CancelamentoService.PAGAMENTO_EXCEDENTE.equals(log.getAcao())));
        verificarEstorno(1);
    }

    @Test
    void semInstanteConfiavelAposPrazoRegistraCreditoParaRevisao() {
        aprovar(false, null);

        servico.processarOrderMercadoPago(ORDER);

        assertEquals("Aprovado", RegistroLog.status(pagamento));
        assertNull(pagamento.getDataConfirmacao());
        assertEquals("Pendente", RegistroLog.status(reserva));
        verificarRevisao();
        verificarEstorno(0);
    }

    @Test
    void observacaoDiretaDoCreditoAntesDoPrazoPreservaFluxoDoPainelDeTeste() {
        observarEm(PRAZO.minusSeconds(1));
        aprovar(false, null);

        servico.processarOrderMercadoPago(ORDER);

        assertEquals("Confirmada", RegistroLog.status(reserva));
        assertEquals(PRAZO.minusSeconds(1), pagamento.getDataConfirmacao());
        verify(cancelamentos).notificarConfirmacao(reserva, false);
    }

    @Test
    void pixExpiradoLocalmenteContinuaBloqueandoOutraCobranca() {
        reserva.setDataExpiracao(PRAZO.plusMinutes(10));
        pagamento.setDataExpiracao(PRAZO);
        pagamento.setQrCodePix("PIX");
        when(pagamentos.findFirstByReserva_IdAndStatus_DescricaoIgnoreCaseOrderByIdDesc(5L, "Pendente"))
                .thenReturn(Optional.of(pagamento));
        when(transacao.execute(any())).thenAnswer(c -> c.<org.springframework.transaction.support.TransactionCallback<?>>getArgument(0)
                .doInTransaction(mock(TransactionStatus.class)));
        when(mercadoPago.consultarOrder(ORDER)).thenAnswer(c -> order(false, "action_required", "waiting_transfer"));

        assertThrows(ResponseStatusException.class, () -> servico.salvar(pagamento, cliente));

        assertEquals("Pendente", RegistroLog.status(pagamento));
        verify(banco).update(contains("INSERT INTO pagamento_operacao"), eq(10L), eq("CANCELAR"));
        verify(mercadoPago, never()).criarOrderPix(anyLong(), any(), any(), any());
    }

    @Test
    void tentativaSemOrderSobreviveAExpiracaoDaReserva() {
        prepararExpiracao();
        pagamento.setMercadoPagoOrderId(null);

        scheduler.verificarReservasExpiradas();

        assertEquals("Cancelada", RegistroLog.status(reserva));
        assertEquals("Pendente", RegistroLog.status(pagamento));
        verifyNoInteractions(mercadoPago);
        verify(banco, never()).update(contains("INSERT INTO pagamento_operacao"), anyLong(), anyString());
    }

    @Test
    void timeoutMantemCobrancaPendenteAteGetConfirmarEncerramento() {
        prepararOperacao();
        when(mercadoPago.consultarOrder(ORDER))
                .thenAnswer(c -> order(false, "action_required", "waiting_transfer"))
                .thenAnswer(c -> order(false, "canceled", "expired"));
        when(mercadoPago.cancelarOrderCartao(ORDER, false, false)).thenThrow(new ResourceAccessException("timeout"));

        operacoes.processar();

        assertEquals("Pendente", RegistroLog.status(pagamento));
        verify(banco, never()).update(contains("SET concluida = TRUE"), eq(7L));

        operacoes.processar();

        assertEquals("Expirado", RegistroLog.status(pagamento));
        verify(mercadoPago).cancelarOrderCartao(ORDER, false, false);
        verify(banco).update(contains("SET concluida = TRUE"), eq(7L));
        verify(logsPagamento).save(argThat(log -> "CobrancaEncerradaNoProvedor".equals(log.getAcao())));
    }

    @Test
    void creditoDuranteCancelamentoEntraNaConciliacaoFinanceira() {
        prepararOperacao();
        aprovar(false, PRAZO.plusSeconds(1));

        operacoes.processar();

        assertEquals("Aprovado", RegistroLog.status(pagamento));
        verificarEstorno(1);
        verify(mercadoPago, never()).cancelarOrderCartao(anyString(), anyBoolean(), anyBoolean());
    }

    @Test void falhaDeConsultaNaoLiberaHorario() {
        prepararExpiracao();
        when(mercadoPago.consultarOrder(ORDER)).thenThrow(new ResourceAccessException("timeout"));
        scheduler.verificarReservasExpiradas();
        verify(reservas, never()).buscarPorIdComBloqueio(anyLong());
        verify(reservas, never()).save(any());
        assertEquals("Pendente", RegistroLog.status(reserva));
    }

    @Test void novaCobrancaEntreConsultaEBloqueioImpedeExpiracao() {
        prepararExpiracao();
        when(mercadoPago.consultarOrder(ORDER)).thenAnswer(c -> {
            pagamento.setMercadoPagoOrderId("OUTRA");
            return order(false, "action_required", "waiting_transfer");
        });
        scheduler.verificarReservasExpiradas();
        assertEquals("Pendente", RegistroLog.status(reserva));
        verify(cancelamentos, never()).solicitarCancelamentoCobranca(any());
    }

    @Test void pagamentoPendenteVencidoSoEnfileiraCancelamento() {
        when(pagamentos.buscarCobrancasParaExpirar(any(), eq(0L), any())).thenReturn(List.of(10L));
        when(pagamentos.findById(10L)).thenReturn(Optional.of(pagamento));
        servico.expirarPagamentosPendentes();
        verify(cancelamentos).solicitarCancelamentoCobranca(pagamento);
        verifyNoInteractions(mercadoPago);
    }

    @Test void prazoRevistoSobBloqueioImpedeCancelamento() {
        when(pagamentos.buscarCobrancasParaExpirar(any(), eq(0L), any())).thenReturn(List.of(10L));
        when(pagamentos.findById(10L)).thenReturn(Optional.of(pagamento));
        reserva.setDataExpiracao(PRAZO.plusHours(1));
        servico.expirarPagamentosPendentes();
        verify(pagamentos).bloquearPorId(10L);
        verify(cancelamentos, never()).solicitarCancelamentoCobranca(any());
    }

    private void prepararOperacao() {
        when(banco.queryForList(contains("FROM pagamento_operacao"), eq(5))).thenReturn(
                List.of(Map.of("id", 7L, "tentativas", 0)), List.of(Map.of("id", 7L, "tentativas", 1)));
        when(transacao.execute(any())).thenAnswer(c -> c.<org.springframework.transaction.support.TransactionCallback<?>>getArgument(0)
                .doInTransaction(mock(TransactionStatus.class)));
        var tentativa = new java.util.concurrent.atomic.AtomicInteger();
        when(banco.update(contains("SET proxima_tentativa"), eq(7L), anyInt(), eq(5))).thenAnswer(c -> {
            tentativa.incrementAndGet();
            return 1;
        });
        when(banco.queryForMap(contains("SELECT concluida"), eq(7L))).thenAnswer(c ->
                Map.of("concluida", false, "tentativas", tentativa.get(), "pagamento_id", 10L));
        when(banco.queryForMap(contains("JOIN pagamento"), eq(7L)))
                .thenReturn(Map.of("operacao", "CANCELAR", "mercado_pago_order_id", ORDER));
        when(banco.update(contains("SET concluida = TRUE"), eq(7L))).thenReturn(1);
    }

    private void prepararExpiracao() {
        when(reservas.buscarIdsReservasExpiradas(any(), anyLong(), any())).thenReturn(List.of(5L));
        when(pagamentos.findById(10L)).thenReturn(Optional.of(pagamento));
        when(pagamentos.buscarIdsPendentesDaReserva(5L)).thenReturn(List.of(10L));
        when(logsReserva.existsByReserva_IdAndAcao(5L, "ExpiracaoAutomatica")).thenReturn(true);
    }

    private void aprovar(boolean cartao, LocalDateTime instante) {
        pagamento.setMetodoPagamento(cartao ? "CARTAO_CREDITO" : "PIX");
        pagamento.setMercadoPagoCheckoutPro(cartao);
        when(mercadoPago.consultarAprovacao("12345", cartao, TAXA)).thenReturn(instante);
        var aprovada = order(cartao, "processed", "accredited");
        if (cartao) when(mercadoPago.consultarOrder(ORDER, true)).thenAnswer(c -> aprovada);
        else when(mercadoPago.consultarOrder(ORDER)).thenAnswer(c -> aprovada);
    }

    private Map<String, Object> order(boolean cartao, String status, String detalhe) {
        String pago = "accredited".equals(detalhe) ? "15.00" : "0.00";
        var meio = cartao
                ? Map.of("id", "visa", "type", "credit_card", "installments", 1)
                : Map.of("id", "pix", "type", "bank_transfer");
        var item = Map.of("id", TRANSACAO, "status", status, "status_detail", detalhe, "reference_id", "12345",
                "amount", "15.00", "paid_amount", pago, "payment_method", meio);
        return Map.of("id", ORDER, "external_reference", "locasport-pagamento-10", "status", status,
                "status_detail", detalhe, "currency", "BRL", "total_amount", "15.00", "total_paid_amount", pago,
                "transactions", Map.of("payments", List.of(item)));
    }

    private void observarEm(LocalDateTime instante) {
        Clock fixo = Clock.fixed(instante.toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
        when(relogio.instant()).thenReturn(fixo.instant());
    }

    private void verificarEstorno(int quantidade) {
        verify(banco, times(quantidade)).update(contains("INSERT INTO pagamento_operacao"), eq(10L), eq("ESTORNAR"));
        verify(mercadoPago, never()).estornarOrder(anyString(), anyBoolean());
    }

    private void verificarRevisao() {
        verify(logsPagamento).save(argThat(log -> "EstornoEmRevisao".equals(log.getAcao())));
    }

    private static ReservaStatus estadoReserva(String descricao) {
        var estado = new ReservaStatus();
        estado.setDescricao(descricao);
        return estado;
    }

    private static PagamentoStatus estadoPagamento(String descricao) {
        var estado = new PagamentoStatus();
        estado.setDescricao(descricao);
        return estado;
    }
}
