package com.locasport.LocaSport;

import com.locasport.LocaSport.Service.CancelamentoService;
import com.locasport.LocaSport.Service.MercadoPagoService;
import com.locasport.LocaSport.Service.OrcamentoPagamentoService;
import com.locasport.LocaSport.Service.PagamentoService;
import com.locasport.LocaSport.config.HorarioLocaSport;
import com.locasport.LocaSport.controller.PagamentoController;
import com.locasport.LocaSport.model.*;
import com.locasport.LocaSport.repository.*;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.TransactionStatus;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PagamentoCartaoTest {
    private static final String URL = "https://www.mercadopago.com.br/checkout/v1/redirect?order_id=ORD-10";
    private final PagamentoRepository pagamentos = mock(PagamentoRepository.class);
    private final ReservaRepository reservas = mock(ReservaRepository.class);
    private final PagamentoStatusRepository statusPagamento = mock(PagamentoStatusRepository.class);
    private final ReservaStatusRepository statusReserva = mock(ReservaStatusRepository.class);
    private final LogPagamentoRepository logs = mock(LogPagamentoRepository.class);
    private final MercadoPagoService mercadoPago = mock(MercadoPagoService.class);
    private final PagamentoService service = new PagamentoService(pagamentos, logs, statusPagamento,
            reservas, statusReserva, mock(LogReservaRepository.class), mercadoPago);
    private final Reserva reserva = new Reserva();
    private final Usuario usuario = new Usuario();

    @BeforeEach
    void preparar() {
        ReflectionTestUtils.setField(service, "cancelamentos", mock(CancelamentoService.class));
        usuario.setId(1L);
        usuario.setEmail("cliente@example.com");
        reserva.setId(5L);
        reserva.setUsuario(usuario);
        reserva.setData(HorarioLocaSport.hoje().plusDays(1));
        reserva.setHora_Inicio(LocalTime.of(15, 0));
        reserva.setDataExpiracao(HorarioLocaSport.agoraUtc().plusMinutes(30));
        reserva.setValor(new BigDecimal("100.00"));
        ReservaStatus pendente = new ReservaStatus();
        pendente.setDescricao("Pendente");
        reserva.setStatus(pendente);
        Arena arena = new Arena();
        arena.setPercentualTaxaReserva(new BigDecimal("15"));
        Quadra quadra = new Quadra();
        quadra.setArena(arena);
        reserva.setQuadra(quadra);
    }

    @ParameterizedTest
    @EnumSource(value = MetodoCartao.class, names = "CARTAO_CREDITO")
    void criaCheckoutSomenteComATaxaEReaproveitaOTentativaPendente(MetodoCartao metodo) {
        prepararTransacoes();
        when(reservas.buscarPorIdComBloqueio(5L)).thenReturn(Optional.of(reserva));
        when(statusPagamento.findByDescricaoIgnoreCase("Pendente")).thenReturn(Optional.of(status("Pendente")));
        when(pagamentos.saveAndFlush(any(Pagamento.class))).thenAnswer(chamada -> {
            Pagamento pagamento = chamada.getArgument(0);
            pagamento.setId(10L);
            when(pagamentos.bloquearPorId(10L)).thenReturn(Optional.of(pagamento));
            return pagamento;
        });
        when(pagamentos.save(any(Pagamento.class))).thenAnswer(chamada -> chamada.getArgument(0));
        when(mercadoPago.criarOrderCartao(eq(10L), eq(new BigDecimal("15.00")),
                any(Duration.class))).thenAnswer(chamada -> Map.of("id", "ORD-10", "checkout_url", URL, "status", "created"));

        var resultado = service.iniciarCartao(5L, metodo, usuario);
        assertEquals(new BigDecimal("15.00"), resultado.valorTaxa());
        assertEquals(new BigDecimal("85.00"), resultado.valorRestante());
        assertEquals(URL, resultado.checkoutUrl());

        Pagamento existente = pagamento(metodo);
        existente.setMercadoPagoCheckoutPro(true);
        existente.setCheckoutCartaoUrl(URL);
        when(pagamentos.bloquearPorId(10L)).thenReturn(Optional.of(existente));
        existente.setDataExpiracao(reserva.getDataExpiracao());
        when(pagamentos.findFirstByReserva_IdAndStatus_DescricaoIgnoreCaseOrderByIdDesc(5L, "Pendente"))
                .thenReturn(Optional.of(existente));
        assertEquals(URL, service.iniciarCartao(5L, metodo, usuario).checkoutUrl());
        verify(mercadoPago, times(1)).criarOrderCartao(anyLong(), any(), any());
    }

    @ParameterizedTest
    @CsvSource({
            "PIX, PIX",
            "PIX, CARTAO_CREDITO",
            "CARTAO_CREDITO, CARTAO_CREDITO",
            "CARTAO_CREDITO, PIX"
    })
    void reservaJaPagaBloqueiaNovaCobrancaDeQualquerMetodo(String metodoAprovado, String novaTentativa) {
        prepararTransacoes();
        reserva.getStatus().setDescricao("Confirmada");
        Pagamento anterior = pagamento(MetodoCartao.CARTAO_CREDITO);
        anterior.setMetodoPagamento(metodoAprovado);
        anterior.setStatus(status("Aprovado"));
        when(reservas.buscarPorIdComBloqueio(5L)).thenReturn(Optional.of(reserva));
        when(pagamentos.existsByReserva_IdAndStatus_DescricaoIgnoreCase(5L, "Aprovado"))
                .thenAnswer(chamada -> anterior.getReserva() == reserva && "Aprovado".equals(anterior.getStatus().getDescricao()));

        var erro = assertThrows(ResponseStatusException.class, () -> iniciarPagamento(novaTentativa));

        assertEquals(HttpStatus.CONFLICT, erro.getStatusCode());
        assertEquals("Esta reserva já possui um pagamento aprovado.", erro.getReason());
        verificarQueNaoCriouCobranca();
    }

    @ParameterizedTest
    @CsvSource({"PIX", "CARTAO_CREDITO"})
    void pagamentoAprovadoTemPrioridadeMesmoComOutraTentativaPendente(String novaTentativa) {
        prepararTransacoes();
        when(reservas.buscarPorIdComBloqueio(5L)).thenReturn(Optional.of(reserva));
        when(pagamentos.existsByReserva_IdAndStatus_DescricaoIgnoreCase(5L, "Aprovado")).thenReturn(true);
        when(pagamentos.existsByReserva_IdAndStatus_DescricaoIgnoreCase(5L, "Pendente")).thenReturn(true);
        when(pagamentos.findFirstByReserva_IdAndStatus_DescricaoIgnoreCaseOrderByIdDesc(5L, "Pendente"))
                .thenReturn(Optional.of(pagamento(MetodoCartao.CARTAO_CREDITO)));

        var erro = assertThrows(ResponseStatusException.class, () -> iniciarPagamento(novaTentativa));

        assertEquals(HttpStatus.CONFLICT, erro.getStatusCode());
        assertEquals("Esta reserva já possui um pagamento aprovado.", erro.getReason());
        var ordem = inOrder(reservas, pagamentos);
        ordem.verify(reservas).buscarPorIdComBloqueio(5L);
        ordem.verify(pagamentos).existsByReserva_IdAndStatus_DescricaoIgnoreCase(5L, "Aprovado");
        verify(pagamentos, never()).existsByReserva_IdAndStatus_DescricaoIgnoreCase(5L, "Pendente");
        verify(pagamentos, never()).findFirstByReserva_IdAndStatus_DescricaoIgnoreCaseOrderByIdDesc(5L, "Pendente");
        verificarQueNaoCriouCobranca();
    }

    @Test
    void verificaDeNovoNaSegundaTransacaoSeHouveAprovacaoEntreAsEtapasDoCartao() {
        prepararTransacoes();
        when(reservas.buscarPorIdComBloqueio(5L)).thenReturn(Optional.of(reserva));
        when(pagamentos.existsByReserva_IdAndStatus_DescricaoIgnoreCase(5L, "Aprovado")).thenReturn(false, true);
        when(pagamentos.findFirstByReserva_IdAndStatus_DescricaoIgnoreCaseOrderByIdDesc(5L, "Pendente"))
                .thenReturn(Optional.of(pagamento(MetodoCartao.CARTAO_CREDITO)));

        var erro = assertThrows(ResponseStatusException.class, () -> iniciarPagamento("CARTAO_CREDITO"));

        assertEquals(HttpStatus.CONFLICT, erro.getStatusCode());
        verify(reservas, times(2)).buscarPorIdComBloqueio(5L);
        verify(pagamentos, never()).bloquearPorId(anyLong());
        verificarQueNaoCriouCobranca();
    }

    @ParameterizedTest
    @CsvSource({"false", "true"})
    void consultasPreservamDadosPagaveisSomenteSemAprovacao(boolean jaAprovado) {
        Pagamento cartao = pagamento(MetodoCartao.CARTAO_CREDITO);
        cartao.setCheckoutCartaoUrl(URL);
        cartao.setDataExpiracao(reserva.getDataExpiracao());
        when(pagamentos.findFirstByReserva_IdAndReserva_Usuario_IdAndMetodoPagamentoInOrderByIdDesc(
                eq(5L), eq(1L), anyList())).thenReturn(Optional.of(cartao));
        Pagamento pix = pagamento(MetodoCartao.CARTAO_CREDITO);
        pix.setMetodoPagamento("PIX");
        pix.setQrCodePix("copia-e-cola");
        pix.setQrCodeBase64("imagem");
        when(pagamentos.findFirstByReserva_IdAndReserva_Usuario_IdAndMetodoPagamentoIgnoreCaseOrderByIdDesc(
                5L, 1L, "PIX")).thenReturn(Optional.of(pix));
        when(pagamentos.existsByReserva_IdAndStatus_DescricaoIgnoreCase(5L, "Aprovado")).thenReturn(jaAprovado);
        usuario.setPerfil("Cliente");
        var usuarios = mock(UsuarioRepository.class);
        when(usuarios.findById(1L)).thenReturn(Optional.of(usuario));
        var controller = new PagamentoController(service, mock(OrcamentoPagamentoService.class),
                usuarios, pagamentos);
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "none").subject("1").build();

        var consultaPix = controller.consultarPix(5L, jwt);
        assertEquals(jaAprovado ? null : "copia-e-cola", consultaPix.codigoPix());
        assertEquals(jaAprovado ? null : "imagem", consultaPix.qrCodeBase64());
        assertEquals(jaAprovado ? null : URL, service.consultarCartao(5L, usuario).checkoutUrl());
        verificarQueNaoCriouCobranca();
    }

    @Test
    void rejeitaTotalForaDaCapacidadeAntesDeGravarPagamento() {
        prepararTransacoes();
        reserva.setValor(new BigDecimal("100000000.00"));
        when(reservas.buscarPorIdComBloqueio(5L)).thenReturn(Optional.of(reserva));
        var erro = assertThrows(IllegalArgumentException.class, () -> iniciarPagamento("PIX"));
        assertTrue(erro.getMessage().contains("capacidade de armazenamento"));
        verificarQueNaoCriouCobranca();
    }

    private void iniciarPagamento(String metodo) {
        if ("PIX".equals(metodo)) {
            Pagamento pix = new Pagamento();
            pix.setReserva(reserva);
            pix.setMetodoPagamento(metodo);
            service.salvar(pix, usuario);
        } else {
            service.iniciarCartao(5L, MetodoCartao.valueOf(metodo), usuario);
        }
    }

    private void verificarQueNaoCriouCobranca() {
        verifyNoInteractions(mercadoPago);
        verify(pagamentos, never()).saveAndFlush(any());
        verify(pagamentos, never()).save(any());
    }

    private void prepararTransacoes() {
        var transacao = mock(TransactionTemplate.class);
        when(transacao.execute(any())).thenAnswer(chamada ->
                chamada.<TransactionCallback<?>>getArgument(0).doInTransaction(mock(TransactionStatus.class)));
        ReflectionTestUtils.setField(service, "transacao", transacao);
    }

    @Test
    void confirmaDebitoSomenteComValorETipoConfirmadosPelaOrder() {
        Pagamento pagamento = pagamento(MetodoCartao.CARTAO_DEBITO);
        when(pagamentos.buscarReservaPorOrder("ORD-10")).thenReturn(Optional.of(5L));
        when(reservas.buscarPorIdComBloqueio(5L)).thenReturn(Optional.of(reserva));
        when(pagamentos.bloquearPorOrder("ORD-10")).thenReturn(Optional.of(pagamento));

        when(mercadoPago.consultarOrder("ORD-10")).thenAnswer(chamada -> order("credit_card", "15.00"));
        assertThrows(IllegalStateException.class, () -> service.processarOrderMercadoPago("ORD-10"));
        when(mercadoPago.consultarOrder("ORD-10")).thenAnswer(chamada -> order("debit_card", "14.99"));
        assertThrows(IllegalStateException.class, () -> service.processarOrderMercadoPago("ORD-10"));
        assertEquals("Pendente", reserva.getStatus().getDescricao());
        verifyNoInteractions(logs);

        ReservaStatus confirmada = new ReservaStatus();
        confirmada.setDescricao("Confirmada");
        when(statusReserva.findByDescricaoIgnoreCase("Confirmada")).thenReturn(Optional.of(confirmada));
        when(statusPagamento.findByDescricaoIgnoreCase("Aprovado")).thenReturn(Optional.of(status("Aprovado")));
        when(mercadoPago.consultarOrder("ORD-10")).thenAnswer(chamada -> order("debit_card", "15.00"));
        service.processarOrderMercadoPago("ORD-10");

        assertEquals(confirmada, reserva.getStatus());
        assertEquals("Aprovado", pagamento.getStatus().getDescricao());
        assertEquals("PAY-10", pagamento.getMercadoPagoPaymentId());
        assertTrue(reserva.isStatus_Pagamento());
        verify(logs).save(any(LogPagamento.class));
    }

    @Test
    void pagamentoComCartaoNaoPodeSerConfirmadoPelaSimulacao() {
        ReflectionTestUtils.setField(service, "simulacaoInternaHabilitada", true);
        when(pagamentos.findById(10L)).thenReturn(Optional.of(pagamento(MetodoCartao.CARTAO_CREDITO)));
        assertEquals(403, assertThrows(ResponseStatusException.class,
                () -> service.simularResultado(10L, usuario, true)).getStatusCode().value());
        verifyNoInteractions(logs, mercadoPago);
    }

    @Test
    void simulacaoDesligadaPorPadraoETambemNaAzureComFlagLigada() {
        assertEquals(403, assertThrows(ResponseStatusException.class,
                () -> service.simularResultado(10L, usuario, true)).getStatusCode().value());

        ReflectionTestUtils.setField(service, "simulacaoInternaHabilitada", true);
        ReflectionTestUtils.setField(service, "nomeSiteAzure", "locasport-api");
        assertEquals(403, assertThrows(ResponseStatusException.class,
                () -> service.simularResultado(10L, usuario, true)).getStatusCode().value());
        assertEquals("Pendente", reserva.getStatus().getDescricao());
        verifyNoInteractions(pagamentos, reservas, mercadoPago);
    }

    @ParameterizedTest
    @CsvSource({
            "PIX, action_required, waiting_transfer",
            "PIX, failed, rejected",
            "PIX, processed, pending",
            "CARTAO_CREDITO, created, created",
            "CARTAO_CREDITO, failed, rejected",
            "CARTAO_CREDITO, processed, pending"
    })
    void pagamentoSemAprovacaoDoProvedorMantemReservaPendente(String metodo, String estado, String detalhe) {
        Pagamento pagamento = prepararConsulta(metodo);
        if ("CARTAO_CREDITO".equals(metodo) && "failed".equals(estado)) {
            when(statusPagamento.findByDescricaoIgnoreCase("Recusado")).thenReturn(Optional.of(status("Recusado")));
        }
        if ("PIX".equals(metodo) && "failed".equals(estado)) {
            when(pagamentos.bloquearPorId(10L)).thenReturn(Optional.of(pagamento));
            when(statusPagamento.findByDescricaoIgnoreCase("Recusado")).thenReturn(Optional.of(status("Recusado")));
        }
        when(mercadoPago.consultarOrder("ORD-10")).thenAnswer(chamada -> Map.of(
                "id", "ORD-10", "external_reference", "locasport-pagamento-10",
                "total_amount", "15.00", "status", estado, "status_detail", detalhe,
                "transactions", Map.of("payments", List.of(Map.of("id", "PAY-10", "amount", "15.00",
                        "status", estado, "payment_method", Map.of("id", "pix", "type", "bank_transfer"))))));

        service.processarOrderMercadoPago("ORD-10");

        assertEquals("Pendente", reserva.getStatus().getDescricao());
        assertNull(pagamento.getDataConfirmacao());
        verify(reservas, never()).save(any(Reserva.class));
    }

    @ParameterizedTest
    @CsvSource({
            "PIX, false",
            "PIX, true",
            "CARTAO_CREDITO, false",
            "CARTAO_CREDITO, true"
    })
    void orderCreditadaSemTransacaoValidaOuDeProducaoNaoConfirma(String metodo, boolean producao) {
        Pagamento pagamento = prepararConsulta(metodo);
        var resposta = new HashMap<>(order("credit_card", "15.00"));
        if (producao) {
            resposta.put("live_mode", true);
        } else {
            resposta.remove("transactions");
        }
        when(mercadoPago.consultarOrder("ORD-10")).thenAnswer(chamada -> resposta);

        assertThrows(IllegalStateException.class, () -> service.processarOrderMercadoPago("ORD-10"));
        assertEquals("Pendente", reserva.getStatus().getDescricao());
        assertEquals("Pendente", pagamento.getStatus().getDescricao());
        verify(reservas, never()).save(any(Reserva.class));
    }

    @ParameterizedTest
    @CsvSource({"PIX, bank_transfer", "CARTAO_CREDITO, credit_card"})
    void confirmaReservaComTransacaoDeTesteValida(String metodo, String tipo) {
        var pagamento = prepararConsulta(metodo);
        var resposta = new HashMap<>(order(tipo, "15.00"));
        if ("PIX".equals(metodo)) {
            resposta.put("transactions", Map.of("payments", List.of(Map.of(
                    "id", "PAY-10", "status", "processed", "status_detail", "accredited",
                    "amount", "15.00", "payment_method", Map.of("id", "pix", "type", tipo)))));
            when(mercadoPago.consultarOrder("ORD-10")).thenAnswer(chamada -> resposta);
        } else {
            pagamento.setMercadoPagoCheckoutPro(true);
            resposta.put("transactions", Map.of("payments", List.of(Map.of(
                    "id", "PAY-10", "status", "processed", "status_detail", "accredited",
                    "amount", "15.00", "paid_amount", "15.00",
                    "payment_method", Map.of("type", tipo, "installments", 1)))));
            when(mercadoPago.consultarOrder("ORD-10", true)).thenAnswer(chamada -> resposta);
        }
        ReservaStatus confirmada = new ReservaStatus();
        confirmada.setDescricao("Confirmada");
        when(statusReserva.findByDescricaoIgnoreCase("Confirmada")).thenReturn(Optional.of(confirmada));
        when(statusPagamento.findByDescricaoIgnoreCase("Aprovado")).thenReturn(Optional.of(status("Aprovado")));

        service.processarOrderMercadoPago("ORD-10");

        assertEquals("Confirmada", reserva.getStatus().getDescricao());
        assertNotNull(pagamento.getDataConfirmacao());
        assertFalse(pagamento.isAprovacaoSimulada());
    }

    private Pagamento prepararConsulta(String metodo) {
        Pagamento pagamento = pagamento(MetodoCartao.CARTAO_CREDITO);
        pagamento.setMetodoPagamento(metodo);
        pagamento.setMercadoPagoPaymentId("PAY-10");
        when(pagamentos.buscarReservaPorOrder("ORD-10")).thenReturn(Optional.of(5L));
        when(reservas.buscarPorIdComBloqueio(5L)).thenReturn(Optional.of(reserva));
        when(pagamentos.bloquearPorOrder("ORD-10")).thenReturn(Optional.of(pagamento));
        return pagamento;
    }

    private Pagamento pagamento(MetodoCartao metodo) {
        Pagamento pagamento = new Pagamento();
        pagamento.setId(10L);
        pagamento.setReserva(reserva);
        pagamento.setStatus(status("Pendente"));
        pagamento.setMetodoPagamento(metodo.name());
        pagamento.setMercadoPagoOrderId("ORD-10");
        pagamento.setValorTaxa(new BigDecimal("15.00"));
        return pagamento;
    }

    private static PagamentoStatus status(String descricao) {
        PagamentoStatus status = new PagamentoStatus();
        status.setDescricao(descricao);
        return status;
    }

    private static Map<String, Object> order(String tipo, String valorPago) {
        return Map.of("id", "ORD-10", "external_reference", "locasport-pagamento-10",
                "status", "processed", "status_detail", "accredited", "currency", "BRL",
                "total_amount", "15.00", "total_paid_amount", valorPago,
                "transactions", Map.of("payments", List.of(Map.of("id", "PAY-10", "status", "processed",
                        "status_detail", "accredited", "amount", "15.00", "payment_method", Map.of("type", tipo)))));
    }
}
