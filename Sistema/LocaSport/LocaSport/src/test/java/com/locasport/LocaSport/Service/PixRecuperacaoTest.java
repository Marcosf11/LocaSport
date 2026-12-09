package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.config.HorarioLocaSport;
import com.locasport.LocaSport.model.*;
import com.locasport.LocaSport.repository.*;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PixRecuperacaoTest {
    private static final BigDecimal TAXA = new BigDecimal("15.00");
    private final PagamentoRepository pagamentos = mock(PagamentoRepository.class);
    private final LogPagamentoRepository logs = mock(LogPagamentoRepository.class);
    private final PagamentoStatusRepository estados = mock(PagamentoStatusRepository.class);
    private final ReservaRepository reservas = mock(ReservaRepository.class);
    private final MercadoPagoService mercadoPago = mock(MercadoPagoService.class);
    private final CancelamentoService cancelamentos = mock(CancelamentoService.class);
    private final Reserva reserva = new Reserva();
    private final Usuario cliente = new Usuario();
    private final AtomicReference<Pagamento> persistido = new AtomicReference<>();
    private final AtomicReference<LogPagamento> ultimoEnvio = new AtomicReference<>();
    private final AtomicReference<String> assinatura = new AtomicReference<>();
    private PagamentoService service;

    @BeforeEach
    void preparar() {
        service = novoServico();
        cliente.setId(1L);
        cliente.setEmail("cliente@example.com");
        reserva.setId(5L);
        reserva.setUsuario(cliente);
        reserva.setStatus(estadoReserva("Pendente"));
        reserva.setData(HorarioLocaSport.hoje().plusDays(1));
        reserva.setHora_Inicio(java.time.LocalTime.NOON);
        reserva.setDataExpiracao(HorarioLocaSport.agoraUtc().plusMinutes(20));
        reserva.setValor(new BigDecimal("100.00"));
        var arena = new Arena();
        arena.setPercentualTaxaReserva(TAXA);
        var quadra = new Quadra();
        quadra.setArena(arena);
        reserva.setQuadra(quadra);
        when(reservas.buscarPorIdComBloqueio(5L)).thenReturn(Optional.of(reserva));
        when(estados.findByDescricaoIgnoreCase(anyString())).thenAnswer(c -> Optional.of(estadoPagamento(c.getArgument(0))));
        when(pagamentos.findFirstByReserva_IdAndStatus_DescricaoIgnoreCaseOrderByIdDesc(5L, "Pendente"))
                .thenAnswer(c -> Optional.ofNullable(persistido.get()).filter(p -> "Pendente".equals(p.getStatus().getDescricao())));
        when(pagamentos.saveAndFlush(any(Pagamento.class))).thenAnswer(c -> {
            Pagamento pagamento = c.getArgument(0);
            pagamento.setId(persistido.get() == null ? 10L : 11L);
            persistido.set(pagamento);
            return pagamento;
        });
        when(pagamentos.save(any(Pagamento.class))).thenAnswer(c -> c.getArgument(0));
        when(pagamentos.bloquearPorId(anyLong())).thenAnswer(c -> Optional.ofNullable(persistido.get()));
        when(logs.findFirstByPagamento_IdAndAcaoOrderByIdDesc(10L, "PixEnvioIniciado"))
                .thenAnswer(c -> Optional.ofNullable(ultimoEnvio.get()));
        when(logs.buscarAssinaturaPix(10L)).thenAnswer(c -> Optional.ofNullable(assinatura.get()));
        when(logs.save(any(LogPagamento.class))).thenAnswer(c -> {
            LogPagamento registro = c.getArgument(0);
            if ("PixEnvioIniciado".equals(registro.getAcao())) ultimoEnvio.set(registro);
            if ("PixPreparado".equals(registro.getAcao())) {
                Map<?, ?> detalhes = (Map<?, ?>) ReflectionTestUtils.getField(registro, "detalhes");
                assinatura.set((String) detalhes.get("assinatura"));
            }
            return registro;
        });
    }

    @Test
    void timeoutAntesDaOrderPreservaTentativaEBloqueiaCartao() {
        doThrow(new ResourceAccessException("timeout")).when(mercadoPago)
                .criarOrderPix(10L, TAXA, cliente.getEmail(), "locasport-pagamento-10");

        assertThrows(ResourceAccessException.class, this::pagar);
        assertEquals("Pendente", persistido.get().getStatus().getDescricao());
        assertNull(persistido.get().getMercadoPagoOrderId());
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class, this::pagar).getStatusCode());
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> service.iniciarCartao(5L, MetodoCartao.CARTAO_CREDITO, cliente)).getStatusCode());
        verify(pagamentos).saveAndFlush(any());
        verificarEnvios(1);
        verify(mercadoPago, never()).criarOrderCartao(anyLong(), any(), any());
    }

    @Test
    void timeoutDepoisDaOrderRecuperaPorReferenciaEmNovaInstanciaDoServico() {
        doThrow(new ResourceAccessException("timeout")).when(mercadoPago)
                .criarOrderPix(10L, TAXA, cliente.getEmail(), "locasport-pagamento-10");
        assertThrows(ResourceAccessException.class, this::pagar);
        var criadoEm = persistido.get().getDataCriacao();
        when(mercadoPago.buscarOrderPix(10L, criadoEm)).thenAnswer(c -> Optional.of(order(10L, "action_required")));
        service = novoServico();

        assertEquals("ORD-10", pagar().getMercadoPagoOrderId());
        assertEquals("QR-10", persistido.get().getQrCodePix());
        verificarEnvios(1);
    }

    @Test
    void reenvioAutorizadoUsaMesmoIdMesmaChaveEMesmoCorpo() {
        ReflectionTestUtils.setField(service, "janelaReenvioPixSegundos", 60);
        when(mercadoPago.criarOrderPix(10L, TAXA, cliente.getEmail(), "locasport-pagamento-10"))
                .thenThrow(new ResourceAccessException("timeout")).thenAnswer(c -> order(10L, "action_required"));
        assertThrows(ResourceAccessException.class, this::pagar);
        ultimoEnvio.get().setData_hora(HorarioLocaSport.agoraUtc().minusSeconds(11));

        assertEquals("ORD-10", pagar().getMercadoPagoOrderId());
        verificarEnvios(2);
        verify(pagamentos).saveAndFlush(any());
    }

    @Test
    void corpoAlteradoOuJanelaEncerradaNaoPermitemNovoPost() {
        ReflectionTestUtils.setField(service, "janelaReenvioPixSegundos", 60);
        doThrow(new ResourceAccessException("timeout")).when(mercadoPago)
                .criarOrderPix(10L, TAXA, cliente.getEmail(), "locasport-pagamento-10");
        assertThrows(ResourceAccessException.class, this::pagar);
        ultimoEnvio.get().setData_hora(HorarioLocaSport.agoraUtc().minusSeconds(11));
        cliente.setEmail("alterado@example.com");
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class, this::pagar).getStatusCode());
        cliente.setEmail("cliente@example.com");
        persistido.get().setDataCriacao(HorarioLocaSport.agoraUtc().minusSeconds(61));
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class, this::pagar).getStatusCode());
        verificarEnvios(1);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void encerramentoDurantePostVinculaOrderSemExporQr(boolean expirada) {
        when(mercadoPago.criarOrderPix(10L, TAXA, cliente.getEmail(), "locasport-pagamento-10"))
                .thenAnswer(c -> {
                    if (expirada) reserva.setDataExpiracao(HorarioLocaSport.agoraUtc().minusSeconds(1));
                    else reserva.setStatus(estadoReserva("Cancelada"));
                    return order(10L, "action_required");
                });

        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class, this::pagar).getStatusCode());
        assertEquals("ORD-10", persistido.get().getMercadoPagoOrderId());
        verify(cancelamentos).solicitarCancelamentoCobranca(persistido.get());
    }

    @Test
    void respostaTardiaPreservaAprovacaoJaRegistrada() {
        when(mercadoPago.criarOrderPix(10L, TAXA, cliente.getEmail(), "locasport-pagamento-10"))
                .thenAnswer(c -> {
                    persistido.get().setStatus(estadoPagamento("Aprovado"));
                    persistido.get().setMercadoPagoOrderId("ORD-10");
                    persistido.get().setMercadoPagoPaymentId("PAY-10");
                    reserva.setStatus(estadoReserva("Confirmada"));
                    return order(10L, "action_required");
                });

        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class, this::pagar).getStatusCode());
        assertEquals("Aprovado", persistido.get().getStatus().getDescricao());
        assertNull(persistido.get().getQrCodePix());
        verify(pagamentos, never()).save(any());
    }

    @Test
    void webhookVinculaTentativaPersistidaMesmoAposExpiracao() {
        doThrow(new ResourceAccessException("timeout")).when(mercadoPago)
                .criarOrderPix(10L, TAXA, cliente.getEmail(), "locasport-pagamento-10");
        assertThrows(ResourceAccessException.class, this::pagar);
        reserva.setDataExpiracao(HorarioLocaSport.agoraUtc().minusMinutes(1));
        when(pagamentos.buscarReservaPorPagamento(10L)).thenReturn(Optional.of(5L));
        when(mercadoPago.consultarOrder("ORD-10")).thenAnswer(c -> order(10L, "processed"));

        assertTrue(service.recuperarPixNotificado("ORD-10"));
        assertEquals("ORD-10", persistido.get().getMercadoPagoOrderId());
        assertNull(persistido.get().getQrCodePix());
    }

    @Test
    void orderAprovadaSemReferenciaNaoEConfirmadaComoEntregaProcessada() {
        when(mercadoPago.consultarOrder("ORD-10")).thenAnswer(c -> {
            var semReferencia = new java.util.HashMap<>(order(10L, "processed"));
            semReferencia.remove("external_reference");
            return semReferencia;
        });

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, assertThrows(ResponseStatusException.class,
                () -> service.recuperarPixNotificado("ORD-10")).getStatusCode());
        verifyNoInteractions(reservas);
    }

    @Test
    void rejeicaoConfirmadaLiberaNovaTentativaElegivel() {
        when(mercadoPago.criarOrderPix(10L, TAXA, cliente.getEmail(), "locasport-pagamento-10"))
                .thenAnswer(c -> order(10L, "failed"));
        when(mercadoPago.criarOrderPix(11L, TAXA, cliente.getEmail(), "locasport-pagamento-11"))
                .thenAnswer(c -> order(11L, "action_required"));

        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class, this::pagar).getStatusCode());
        assertEquals("Recusado", persistido.get().getStatus().getDescricao());
        assertEquals("ORD-11", pagar().getMercadoPagoOrderId());
        verify(pagamentos, times(2)).saveAndFlush(any());
    }

    private PagamentoService novoServico() {
        var inst = new PagamentoService(pagamentos, logs, estados, reservas, mock(ReservaStatusRepository.class),
                mock(LogReservaRepository.class), mercadoPago);
        var tx = mock(TransactionTemplate.class);
        when(tx.execute(any())).thenAnswer(c ->
                c.<TransactionCallback<?>>getArgument(0).doInTransaction(mock(TransactionStatus.class)));
        doAnswer(c -> {
            c.<Consumer<TransactionStatus>>getArgument(0).accept(mock(TransactionStatus.class));
            return null;
        }).when(tx).executeWithoutResult(any());
        ReflectionTestUtils.setField(inst, "transacao", tx);
        ReflectionTestUtils.setField(inst, "cancelamentos", cancelamentos);
        return inst;
    }

    private Pagamento pagar() {
        var entrada = new Pagamento();
        entrada.setReserva(reserva);
        entrada.setMetodoPagamento("PIX");
        return service.salvar(entrada, cliente);
    }

    private void verificarEnvios(int vezes) {
        verify(mercadoPago, times(vezes)).criarOrderPix(anyLong(), any(), anyString(), anyString());
    }

    private static PagamentoStatus estadoPagamento(String descricao) {
        var estado = new PagamentoStatus();
        estado.setDescricao(descricao);
        return estado;
    }

    private static ReservaStatus estadoReserva(String descricao) {
        var estado = new ReservaStatus();
        estado.setDescricao(descricao);
        return estado;
    }

    private static Map<String, Object> order(long id, String status) {
        return Map.of("id", "ORD-" + id, "external_reference", "locasport-pagamento-" + id,
                "status", status, "status_detail", "processed".equals(status) ? "accredited" : "waiting_transfer",
                "total_amount", "15.00", "transactions", Map.of("payments", List.of(Map.of(
                        "id", "PAY-" + id, "amount", "15.00", "status", status,
                        "payment_method", Map.of("id", "pix", "type", "bank_transfer", "qr_code", "QR-" + id)))));
    }
}
