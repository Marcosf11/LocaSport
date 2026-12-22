package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.config.HorarioLocaSport;
import com.locasport.LocaSport.model.*;
import com.locasport.LocaSport.repository.*;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.time.*;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CancelamentoEstornoTest {
    private static final Instant AGORA = Instant.parse("2026-11-26T17:39:00Z");
    private static final LocalDateTime CANCELADA_EM = HorarioLocaSport.emUtc(AGORA);
    private static final BigDecimal TAXA = new BigDecimal("15.00");
    private static final String ORDER = "ORD-10";
    private static final String PAGAMENTO_MP = "PAY-10";
    private final JdbcTemplate banco = mock(JdbcTemplate.class);
    private final ReservaRepository reservas = mock(ReservaRepository.class);
    private final ReservaStatusRepository statusReserva = mock(ReservaStatusRepository.class);
    private final PagamentoRepository pagamentos = mock(PagamentoRepository.class);
    private final PagamentoStatusRepository statusPagamento = mock(PagamentoStatusRepository.class);
    private final LogReservaRepository logsReserva = mock(LogReservaRepository.class);
    private final LogPagamentoRepository logsPagamento = mock(LogPagamentoRepository.class);
    private final MercadoPagoService mercadoPago = mock(MercadoPagoService.class);
    private final TransactionTemplate transacao = mock(TransactionTemplate.class);
    private final CancelamentoService cancelamentos = new CancelamentoService(reservas, statusReserva,
            pagamentos, logsReserva, logsPagamento, banco, Clock.fixed(AGORA, ZoneOffset.UTC));
    private final PagamentoService servicoPagamento = new PagamentoService(pagamentos, logsPagamento,
            statusPagamento, reservas, statusReserva, logsReserva, mercadoPago);
    private final OperacaoPagamentoScheduler scheduler = new OperacaoPagamentoScheduler(banco, transacao,
            mercadoPago, servicoPagamento, pagamentos, reservas, statusPagamento, logsPagamento, cancelamentos,
            5, 60, 3600);
    private final Reserva reserva = new Reserva();
    private final Usuario cliente = new Usuario();
    private final Pagamento pagamento = new Pagamento();

    @BeforeEach
    void preparar() {
        ReflectionTestUtils.setField(servicoPagamento, "cancelamentos", cancelamentos);
        var arena = new Arena();
        arena.setNome("Arena de teste");
        var quadra = new Quadra();
        quadra.setId(3L);
        quadra.setArena(arena);
        quadra.setDescricao("Quadra de teste");
        cliente.setId(1L);
        cliente.setPerfil("Cliente");
        reserva.setId(5L);
        reserva.setUsuario(cliente);
        reserva.setQuadra(quadra);
        reserva.setStatus(statusReserva("Confirmada"));
        definirInicio(23);
        pagamento.setId(10L);
        pagamento.setReserva(reserva);
        pagamento.setValorTaxa(TAXA);
        pagamento.setMetodoPagamento("PIX");
        pagamento.setMercadoPagoPaymentId(PAGAMENTO_MP);
        pagamento.setMercadoPagoOrderId(ORDER);
        pagamento.setStatus(statusPagamento("Aprovado"));
        pagamento.setDataConfirmacao(CANCELADA_EM.minusMinutes(5));
        when(reservas.findById(5L)).thenReturn(Optional.of(reserva));
        when(reservas.buscarPorIdComBloqueio(5L)).thenReturn(Optional.of(reserva));
        when(pagamentos.findByReserva_IdOrderByIdDesc(5L)).thenReturn(List.of(pagamento));
        when(statusReserva.findByDescricaoIgnoreCase("Cancelada")).thenReturn(Optional.of(statusReserva("Cancelada")));
        when(banco.update(contains("INSERT INTO pagamento_operacao"), eq(10L), anyString())).thenReturn(1);
    }

    @ParameterizedTest
    @CsvSource({"25,true", "24,true", "23,false"})
    void cancelamentoClienteRespeitaLimiteDe24Horas(int horas, boolean direito) {
        definirInicio(horas);
        var previa = cancelamentos.previa(5L, cliente);

        cancelamentos.cancelar(5L, cliente, new CancelamentoService.Confirmacao("Imprevisto", previa));

        assertEquals(direito, previa.direitoEstorno());
        assertEquals("Cancelada", reserva.getStatus().getDescricao());
        verify(banco).update(contains("INSERT INTO reserva_cancelamento"), eq(5L), eq(1L),
                eq(CANCELADA_EM), eq("Imprevisto"), eq("CLIENTE"), eq(direito));
        verificarEstorno(direito);
        verify(banco, times(direito ? 0 : 1)).update(contains("SET valor_retido"), eq(TAXA), eq(5L));
    }

    @ParameterizedTest
    @CsvSource({"Pendente,PIX", "Confirmada,CARTAO", "Ativo,PIX"})
    void bloqueioNotificaClienteEUsaEstornoAdministrativo(String situacao, String metodo) {
        var admin = new Usuario();
        admin.setId(2L);
        admin.setPerfil("Administrador");
        reserva.setStatus(statusReserva(situacao));
        pagamento.setMetodoPagamento(metodo);
        var pendencias = cancelamentos.cancelarPorInterdicao(List.of(reserva), admin, "Piso molhado");
        assertEquals(new CancelamentoService.Pendencias(1, 0, 0), pendencias);
        assertEquals("Cancelada", reserva.getStatus().getDescricao());
        verify(banco).update(contains("INSERT INTO reserva_cancelamento"), eq(5L), eq(2L),
                eq(CANCELADA_EM), eq("Piso molhado"), eq("ADMINISTRADOR"), eq(true));
        verify(banco).update(contains("INSERT INTO notificacao_cliente"), eq(1L), eq(5L), eq(0L),
                eq("CancelamentoInterdicao"), eq("Reserva cancelada"), contains("Piso molhado"));
        verificarEstorno(true);
    }

    @Test
    void interdicaoComMenosDe24HorasEnfileiraEstornoIntegral() {
        when(reservas.futurasComBloqueio(eq(3L), any(), any())).thenReturn(List.of(reserva));

        cancelamentos.interditar(3L, cliente, "Interdição", 1);

        verificarEstorno(true);
        verify(banco, never()).update(contains("SET valor_retido"), eq(TAXA), eq(5L));
    }

    @Test
    void reservaGratuitaPodeSerCanceladaSemOperacaoFinanceira() {
        when(pagamentos.findByReserva_IdOrderByIdDesc(5L)).thenReturn(List.of());

        cancelamentos.cancelar(5L, cliente, new CancelamentoService.Confirmacao("Imprevisto",
                cancelamentos.previa(5L, cliente)));

        assertEquals("Cancelada", reserva.getStatus().getDescricao());
        verify(banco, never()).update(contains("INSERT INTO pagamento_operacao"), anyLong(), anyString());
    }

    @Test
    void pagamentoPendenteGeraApenasCancelamentoDaOrder() {
        pagamento.setStatus(statusPagamento("Pendente"));

        cancelamentos.cancelar(5L, cliente, new CancelamentoService.Confirmacao("Imprevisto",
                cancelamentos.previa(5L, cliente)));

        verificarEstorno(false);
        verify(banco).update(contains("INSERT INTO pagamento_operacao"), eq(10L), eq("CANCELAR"));
    }

    @ParameterizedTest
    @CsvSource({
            "PIX,-5,true,true,false",
            "PIX,-5,false,false,true",
            "PIX,5,false,true,false",
            "CARTAO_CREDITO,-5,false,false,true",
            "CARTAO_CREDITO,5,false,true,false"
    })
    void reconciliacaoComparaHorarioEfetivoEIgnoraRepeticao(String metodo, int minutos, boolean direito,
            boolean estorno, boolean retencao) throws Exception {
        boolean cartao = !"PIX".equals(metodo);
        prepararReconciliacao(cartao);
        registro("CLIENTE", direito);
        LocalDateTime aprovadaEm = CANCELADA_EM.plusMinutes(minutos);
        when(mercadoPago.consultarAprovacao("12345", cartao, TAXA)).thenReturn(aprovadaEm);

        servicoPagamento.processarOrderMercadoPago(ORDER, cartao);
        servicoPagamento.processarOrderMercadoPago(ORDER, cartao);

        assertEquals("Cancelada", reserva.getStatus().getDescricao());
        assertEquals(aprovadaEm, pagamento.getDataConfirmacao());
        verificarEstorno(estorno);
        verify(banco, times(retencao ? 1 : 0)).update(contains("SET valor_retido"), eq(TAXA), eq(5L));
        verify(mercadoPago, times(1)).consultarAprovacao("12345", cartao, TAXA);
        verify(reservas, never()).save(any(Reserva.class));
    }

    @ParameterizedTest
    @CsvSource({"CLIENTE,false", "DESCONHECIDA,true"})
    void evidenciasInsuficientesGeramRevisaoSemIrAoProvedorParaEstornar(String origem, boolean temData)
            throws Exception {
        prepararReconciliacao(false);
        registro(origem, true);
        if (temData) when(mercadoPago.consultarAprovacao("12345", false, TAXA)).thenReturn(CANCELADA_EM.plusMinutes(5));

        servicoPagamento.processarOrderMercadoPago(ORDER, false);

        verificarEstorno(false);
        verify(logsPagamento).save(argThat(log -> "EstornoEmRevisao".equals(log.getAcao())));
        verify(mercadoPago, never()).estornarOrder(anyString(), anyBoolean());
    }

    @Test
    void executorNaoReexecutaOperacaoJaConcluida() {
        prepararExecutor(true);

        scheduler.processar();

        verifyNoInteractions(mercadoPago);
    }

    @Test
    void executorRevalidaDireitoAntesDeEnviarEstorno() throws Exception {
        prepararExecutor(false);
        registro("CLIENTE", false);
        when(mercadoPago.consultarOrder(ORDER)).thenAnswer(chamada -> order(false));

        scheduler.processar();

        verify(mercadoPago, never()).estornarOrder(anyString(), anyBoolean());
        assertNull(pagamento.getDataEstorno());
    }

    @ParameterizedTest
    @CsvSource({"1,180", "2,240", "3,480"})
    void falhaTemporariaAgendaBackoffERespeitaRetryAfter(int anteriores, long espera) {
        prepararExecutor(false, anteriores);
        var headers = new org.springframework.http.HttpHeaders();
        headers.set("Retry-After", "180");
        var erro = org.springframework.web.client.HttpClientErrorException.create(
                org.springframework.http.HttpStatus.TOO_MANY_REQUESTS, "", headers, null, null);
        when(mercadoPago.consultarOrder(ORDER)).thenThrow(
                new org.springframework.web.client.RestClientException("Indisponível", erro));

        scheduler.processar();

        verify(banco).update(contains("TIMESTAMPADD"), eq("TEMPORARIA:HTTP_429"), eq(espera), eq(7L),
                eq(anteriores + 1));
        verify(mercadoPago, never()).estornarOrder(anyString(), anyBoolean());
        verifyNoInteractions(logsPagamento);
    }

    @Test
    void limiteEncaminhaUltimaFalhaESuspendeOperacaoLegadaSemAlterarRegistro() {
        prepararExecutor(false, 4);
        when(mercadoPago.consultarOrder(ORDER)).thenThrow(new ResourceAccessException("Timeout de consulta"));
        when(banco.queryForList(contains("tentativas < ?"), eq(5))).thenReturn(
                List.of(Map.of("id", 7L, "tentativas", 4)),
                List.of(Map.of("id", 7L, "tentativas", 5), Map.of("id", 42L, "tentativas", 12)));

        scheduler.processar();
        scheduler.processar();

        verify(mercadoPago, times(1)).consultarOrder(ORDER);
        verify(banco).update(contains("SET ultimo_erro"), eq("REVISAO:TEMPORARIA"), eq(7L), eq(5));
        verify(banco, never()).update(contains("tentativas = tentativas + 1"), eq(42L), anyInt(), anyInt());
        verifyNoInteractions(logsPagamento);
    }

    @Test
    void falhaPermanenteEncaminhaParaRevisaoSemReagendar() {
        prepararExecutor(false);
        var erro = org.springframework.web.client.HttpClientErrorException.create(
                org.springframework.http.HttpStatus.FORBIDDEN, "", null, null, null);
        when(mercadoPago.consultarOrder(ORDER)).thenThrow(erro);

        scheduler.processar();

        verify(banco).update(contains("SET ultimo_erro"), eq("REVISAO:PERMANENTE:HTTP_403"), eq(7L), eq(1));
        verify(banco, never()).update(contains("TIMESTAMPADD"), anyString(), anyLong(), anyLong(), anyInt());
        verify(mercadoPago, never()).estornarOrder(anyString(), anyBoolean());
        verifyNoInteractions(logsPagamento);
    }

    @Test
    void timeoutDoEstornoPreservaOperacaoParaReconciliacao() throws Exception {
        prepararExecutor(false);
        registro("CLIENTE", true);
        when(mercadoPago.consultarOrder(ORDER)).thenAnswer(chamada -> order(false));
        when(mercadoPago.estornarOrder(ORDER, false)).thenThrow(new ResourceAccessException("timeout"));

        scheduler.processar();

        verify(mercadoPago).estornarOrder(ORDER, false);
        verify(banco).update(contains("TIMESTAMPADD"), eq("DESCONHECIDA"), eq(60L), eq(7L), eq(1));
        verify(banco, never()).update(contains("SET concluida = TRUE"), anyLong());
        assertNull(pagamento.getDataEstorno());
    }

    @Test
    void saldoInsuficienteAposEstornoParcialNaoDisparaEstornoIntegral() {
        prepararExecutor(false);
        when(mercadoPago.consultarOrder(ORDER)).thenAnswer(chamada -> orderComEstorno("5.00"));

        scheduler.processar();

        verify(mercadoPago, never()).estornarOrder(anyString(), anyBoolean());
        assertNull(pagamento.getDataEstorno());
    }

    @Test
    void estornoIntegralExternoJaExecutadoEConfirmadoSemNovoPost() {
        prepararExecutor(false);
        when(mercadoPago.consultarOrder(ORDER)).thenAnswer(chamada -> orderComEstorno("15.00"));
        when(banco.update(contains("SET concluida = TRUE"), eq(7L))).thenReturn(1);
        when(statusPagamento.findByDescricaoIgnoreCase("Estornado")).thenReturn(Optional.of(statusPagamento("Estornado")));

        scheduler.processar();

        verify(mercadoPago, never()).estornarOrder(anyString(), anyBoolean());
        assertEquals("Estornado", pagamento.getStatus().getDescricao());
        assertNotNull(pagamento.getDataEstorno());
        verify(banco).update(contains("SET concluida = TRUE"), eq(7L));
    }

    @Test
    void confirmaEstornoNovoSomenteDepoisDeConsultarNovamenteAOrder() throws Exception {
        prepararExecutor(false);
        registro("CLIENTE", true);
        when(mercadoPago.consultarOrder(ORDER)).thenAnswer(chamada -> order(false))
                .thenAnswer(chamada -> orderComEstorno("15.00"));
        when(banco.update(contains("SET concluida = TRUE"), eq(7L))).thenReturn(1);
        when(statusPagamento.findByDescricaoIgnoreCase("Estornado")).thenReturn(Optional.of(statusPagamento("Estornado")));

        scheduler.processar();

        var sequencia = inOrder(mercadoPago);
        sequencia.verify(mercadoPago).consultarOrder(ORDER);
        sequencia.verify(mercadoPago).estornarOrder(ORDER, false);
        sequencia.verify(mercadoPago).consultarOrder(ORDER);
        assertEquals("Estornado", pagamento.getStatus().getDescricao());
    }

    @Test
    void consultaDataEfetivaDaReferenciaDePagamentoEConverteParaUtc() {
        var builder = RestClient.builder().baseUrl("https://api.mercadopago.com");
        var servidor = MockRestServiceServer.bindTo(builder).build();
        servidor.expect(requestTo("https://api.mercadopago.com/v1/payments/12345"))
                .andRespond(withSuccess("""
                        {"id":12345,"status":"approved","currency_id":"BRL","live_mode":false,
                         "transaction_amount":15.00,"date_approved":"2026-11-26T14:34:00-03:00"}
                        """, MediaType.APPLICATION_JSON));

        var aprovadaEm = new MercadoPagoService(builder.build()).consultarAprovacao("12345", false, TAXA);

        assertEquals(CANCELADA_EM.minusMinutes(5), aprovadaEm);
        servidor.verify();
    }

    private void prepararReconciliacao(boolean cartao) {
        prepararVinculoDaOrder();
        pagamento.setStatus(statusPagamento("Pendente"));
        pagamento.setDataConfirmacao(null);
        pagamento.setMercadoPagoCheckoutPro(cartao);
        pagamento.setMetodoPagamento(cartao ? "CARTAO_CREDITO" : "PIX");
        when(statusPagamento.findByDescricaoIgnoreCase("Aprovado")).thenReturn(Optional.of(statusPagamento("Aprovado")));
        if (cartao) when(mercadoPago.consultarOrder(ORDER, true)).thenAnswer(chamada -> order(true));
        else when(mercadoPago.consultarOrder(ORDER)).thenAnswer(chamada -> order(false));
    }

    @ParameterizedTest
    @CsvSource({"PIX,PIX", "CARTAO_CREDITO,CARTAO_CREDITO", "PIX,CARTAO_CREDITO", "CARTAO_CREDITO,PIX"})
    void aprovaOutroMetodoOuOMesmoSemTrocarAQuitacao(String titular, String novaOrder) {
        prepararReconciliacao(!"PIX".equals(novaOrder));
        reserva.setStatus(statusReserva("Confirmada"));
        Pagamento original = vincularPagamentoTitular(titular);

        servicoPagamento.processarOrderMercadoPago(ORDER);
        servicoPagamento.processarOrderMercadoPago(ORDER);

        assertEquals("Aprovado", pagamento.getStatus().getDescricao());
        assertEquals("Aprovado", original.getStatus().getDescricao());
        assertEquals("Confirmada", reserva.getStatus().getDescricao());
        verificarEstorno(true);
        verify(logsPagamento).save(argThat(log -> CancelamentoService.PAGAMENTO_EXCEDENTE.equals(log.getAcao())));
        verifyNoInteractions(logsReserva);
        verify(reservas, never()).save(any());
    }

    @Test
    void semVinculoHistoricoDeQuitacaoNaoSupoeQualPagamentoDeveSerEstornado() {
        prepararReconciliacao(false);
        reserva.setStatus(statusReserva("Confirmada"));

        servicoPagamento.processarOrderMercadoPago(ORDER);

        assertEquals("Aprovado", pagamento.getStatus().getDescricao());
        verificarEstorno(false);
        verify(logsPagamento).save(argThat(log -> CancelamentoService.QUITACAO_EM_REVISAO.equals(log.getAcao())));
    }

    @Test
    void referenciaDivergenteNaoRegistraRecebimentoNemSolicitaEstorno() {
        prepararReconciliacao(false);
        when(mercadoPago.consultarOrder(ORDER)).thenAnswer(chamada -> {
            var divergente = new HashMap<>(order(false));
            divergente.put("external_reference", "locasport-pagamento-999");
            return divergente;
        });

        assertThrows(IllegalStateException.class, () -> servicoPagamento.processarOrderMercadoPago(ORDER));
        assertEquals("Pendente", pagamento.getStatus().getDescricao());
        verificarEstorno(false);
        verifyNoInteractions(logsPagamento);
    }

    @Test
    void excedenteEmReservaCanceladaTemJustificativaPropriaSemReabrirReserva() {
        prepararReconciliacao(false);
        vincularPagamentoTitular("PIX");

        servicoPagamento.processarOrderMercadoPago(ORDER);

        assertEquals("Cancelada", reserva.getStatus().getDescricao());
        verificarEstorno(true);
        verify(banco, never()).update(contains("SET valor_retido"), any(), any());
        verifyNoInteractions(logsReserva);
    }

    @Test
    void excedenteComOperacaoExistenteNaoInsereSegundaOperacao() {
        prepararReconciliacao(false);
        vincularPagamentoTitular("PIX");
        when(banco.queryForObject(contains("SELECT EXISTS"), eq(Boolean.class), eq(10L), eq("ESTORNAR")))
                .thenReturn(true);

        servicoPagamento.processarOrderMercadoPago(ORDER);

        verificarEstorno(false);
        verify(logsPagamento).save(argThat(log -> CancelamentoService.PAGAMENTO_EXCEDENTE.equals(log.getAcao())));
    }

    @Test
    void valorDivergenteNaoReconheceExcedenteNemEnfileiraEstorno() {
        prepararReconciliacao(false);
        vincularPagamentoTitular("PIX");
        when(mercadoPago.consultarOrder(ORDER)).thenAnswer(chamada -> {
            var divergente = new HashMap<>(order(false));
            divergente.put("total_amount", "16.00");
            return divergente;
        });

        assertThrows(IllegalStateException.class, () -> servicoPagamento.processarOrderMercadoPago(ORDER));
        verificarEstorno(false);
        verifyNoInteractions(logsPagamento);
    }

    @Test
    void executorColocaExcedenteEmRevisaoSeVinculoComTitularDesaparecer() {
        prepararExecutor(false);
        when(logsPagamento.existsByPagamento_IdAndAcaoIn(eq(10L), anyList())).thenReturn(true);
        when(mercadoPago.consultarOrder(ORDER)).thenAnswer(chamada -> order(false));

        scheduler.processar();

        verify(mercadoPago, never()).estornarOrder(anyString(), anyBoolean());
        assertNull(pagamento.getDataEstorno());
    }

    @ParameterizedTest
    @CsvSource({"false,false", "true,false", "false,true"})
    void executorDeExcedenteReconciliaSemAlterarReservaOuTitular(boolean jaEstornado, boolean timeout) {
        prepararExecutor(false);
        reserva.setStatus(statusReserva("Confirmada"));
        Pagamento original = vincularPagamentoTitular("PIX");
        when(logsPagamento.existsByPagamento_IdAndAcaoIn(eq(10L), anyList())).thenReturn(true);
        when(mercadoPago.consultarOrder(ORDER)).thenAnswer(chamada -> jaEstornado ? orderComEstorno("15.00") : order(false))
                .thenAnswer(chamada -> orderComEstorno("15.00"));
        if (timeout) when(mercadoPago.estornarOrder(ORDER, false)).thenThrow(new ResourceAccessException("timeout"));
        when(banco.update(contains("SET concluida = TRUE"), eq(7L))).thenReturn(1);
        when(statusPagamento.findByDescricaoIgnoreCase("Estornado")).thenReturn(Optional.of(statusPagamento("Estornado")));

        scheduler.processar();

        verify(mercadoPago, times(jaEstornado ? 0 : 1)).estornarOrder(ORDER, false);
        assertEquals(timeout ? "Aprovado" : "Estornado", pagamento.getStatus().getDescricao());
        assertEquals("Confirmada", reserva.getStatus().getDescricao());
        assertEquals("Aprovado", original.getStatus().getDescricao());
        assertNull(original.getDataEstorno());
    }

    private Pagamento vincularPagamentoTitular(String metodo) {
        var original = new Pagamento();
        original.setId(11L);
        original.setReserva(reserva);
        original.setMetodoPagamento(metodo);
        original.setStatus(statusPagamento("Aprovado"));
        original.setMercadoPagoOrderId("ORD-TITULAR");
        original.setMercadoPagoPaymentId("PAY-TITULAR");
        original.setValorTaxa(TAXA);
        when(pagamentos.buscarQuitacoesComBloqueio(5L)).thenReturn(List.of(11L));
        when(pagamentos.bloquearPorId(11L)).thenReturn(Optional.of(original));
        return original;
    }

    @Test void falhaAoAssumirNaoInterrompeFila() {
        prepararExecutor(true);
        when(banco.queryForList(contains("ORDER BY proxima_tentativa"), eq(5))).thenReturn(
                List.of(Map.of("id",6L,"tentativas",0),Map.of("id",7L,"tentativas",0)));
        when(banco.update(contains("tentativas = tentativas + 1"),eq(6L),eq(0),eq(5)))
                .thenThrow(new IllegalStateException());
        scheduler.processar();
        verify(banco).queryForMap(contains("SELECT concluida"),eq(7L));
    }

    @Test void falhaAoRegistrarErroNaoInterrompeFila() {
        prepararExecutor(false);
        when(banco.queryForList(contains("ORDER BY proxima_tentativa"),eq(5))).thenReturn(
                List.of(Map.of("id",7L,"tentativas",0),Map.of("id",8L,"tentativas",0)));
        when(mercadoPago.consultarOrder(ORDER)).thenThrow(new ResourceAccessException("timeout"));
        when(banco.update(contains("TIMESTAMPADD"),anyString(),anyLong(),eq(7L),eq(1)))
                .thenThrow(new IllegalStateException());
        scheduler.processar();
        verify(banco).update(contains("tentativas = tentativas + 1"),eq(8L),eq(0),eq(5));
    }

    @Test void tentativaSubstituidaNaoEnviaEstorno() throws Exception {
        prepararExecutor(false);
        registro("CLIENTE", true);
        when(mercadoPago.consultarOrder(ORDER)).thenAnswer(c -> order(false));
        when(banco.queryForMap(contains("SELECT concluida"),eq(7L))).thenReturn(
                Map.of("concluida",false,"tentativas",1,"pagamento_id",10L),
                Map.of("concluida",false,"tentativas",2,"pagamento_id",10L));
        scheduler.processar();
        verify(banco,times(2)).queryForMap(contains("SELECT concluida"),eq(7L));
        verify(mercadoPago,never()).estornarOrder(anyString(),anyBoolean());
    }

    @Test void provedorSempreForaDaTransacaoDeEstorno() throws Exception {
        prepararExecutor(false);
        registro("CLIENTE", true);
        var emTransacao = new java.util.concurrent.atomic.AtomicBoolean();
        doAnswer(c -> {
            emTransacao.set(true);
            try {
                return c.<org.springframework.transaction.support.TransactionCallback<?>>getArgument(0)
                        .doInTransaction(mock(TransactionStatus.class));
            } finally { emTransacao.set(false); }
        }).when(transacao).execute(any());
        when(mercadoPago.consultarOrder(ORDER)).thenAnswer(c -> {
            assertFalse(emTransacao.get());
            return order(false);
        });
        when(mercadoPago.estornarOrder(ORDER,false)).thenAnswer(c -> {
            assertFalse(emTransacao.get());
            throw new ResourceAccessException("timeout");
        });
        scheduler.processar();
        verify(mercadoPago).estornarOrder(ORDER,false);
    }

    private void prepararExecutor(boolean concluida) {
        prepararExecutor(concluida, 0);
    }

    private void prepararExecutor(boolean concluida, int anteriores) {
        prepararVinculoDaOrder();
        when(transacao.execute(any())).thenAnswer(c -> c.<org.springframework.transaction.support.TransactionCallback<?>>getArgument(0)
                .doInTransaction(mock(TransactionStatus.class)));
        when(banco.queryForList(contains("ORDER BY proxima_tentativa"), eq(5)))
                .thenReturn(List.of(Map.of("id", 7L, "tentativas", anteriores)));
        when(banco.update(contains("tentativas = tentativas + 1"), eq(7L), eq(anteriores), eq(5))).thenReturn(1);
        when(banco.queryForMap(contains("FROM pagamento_operacao o JOIN"), eq(7L)))
                .thenReturn(Map.of("operacao", "ESTORNAR", "mercado_pago_order_id", ORDER));
        when(banco.queryForMap(contains("SELECT concluida"), eq(7L)))
                .thenReturn(Map.of("concluida", concluida, "tentativas", anteriores + 1, "pagamento_id", 10L));
    }

    private void prepararVinculoDaOrder() {
        reserva.setStatus(statusReserva("Cancelada"));
        when(pagamentos.buscarReservaPorOrder(ORDER)).thenReturn(Optional.of(5L));
        when(pagamentos.bloquearPorOrder(ORDER)).thenReturn(Optional.of(pagamento));
    }

    private void registro(String origem, boolean direito) throws Exception {
        ResultSet linha = mock(ResultSet.class);
        when(linha.getObject("data_hora", LocalDateTime.class)).thenReturn(CANCELADA_EM);
        when(linha.getString("origem")).thenReturn(origem);
        when(linha.getObject("direito_estorno", Boolean.class)).thenReturn(direito);
        when(linha.getBigDecimal("valor_retido")).thenReturn(BigDecimal.ZERO);
        when(banco.query(contains("FROM reserva_cancelamento"), any(RowMapper.class), eq(5L)))
                .thenAnswer(chamada -> List.of(chamada.<RowMapper<?>>getArgument(1).mapRow(linha, 0)));
    }

    private void verificarEstorno(boolean esperado) {
        verify(banco, times(esperado ? 1 : 0)).update(contains("INSERT INTO pagamento_operacao"),
                eq(10L), eq("ESTORNAR"));
    }

    private void definirInicio(int horas) {
        var inicio = AGORA.plus(Duration.ofHours(horas)).atZone(HorarioLocaSport.FUSO_ARENAS);
        reserva.setData(inicio.toLocalDate());
        reserva.setHora_Inicio(inicio.toLocalTime());
        reserva.setHora_Fim(inicio.plusHours(1).toLocalTime());
    }

    private static ReservaStatus statusReserva(String nome) {
        var estado = new ReservaStatus();
        estado.setDescricao(nome);
        return estado;
    }

    private static PagamentoStatus statusPagamento(String nome) {
        var estado = new PagamentoStatus();
        estado.setDescricao(nome);
        return estado;
    }

    private static Map<String, Object> order(boolean cartao) {
        var meio = cartao ? Map.of("type", "credit_card", "installments", 1)
                : Map.of("type", "bank_transfer", "id", "pix");
        return Map.of("id", ORDER, "external_reference", "locasport-pagamento-10", "status", "processed",
                "status_detail", "accredited", "currency", "BRL", "total_amount", "15.00", "total_paid_amount", "15.00",
                "transactions", Map.of("payments", List.of(Map.of("id", PAGAMENTO_MP, "reference_id", "12345",
                        "status", "processed", "status_detail", "accredited", "amount", "15.00", "paid_amount", "15.00",
                        "payment_method", meio))));
    }

    private static Map<String, Object> orderComEstorno(String valor) {
        var resposta = new HashMap<>(order(false));
        var transacoes = (Map<?, ?>) resposta.get("transactions");
        resposta.put("transactions", Map.of("payments", transacoes.get("payments"), "refunds",
                List.of(Map.of("id", "REF-1", "transaction_id", PAGAMENTO_MP, "status", "processed", "amount", valor))));
        return resposta;
    }
}
