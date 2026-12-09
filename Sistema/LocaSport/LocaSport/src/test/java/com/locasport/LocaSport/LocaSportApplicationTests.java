
package com.locasport.LocaSport;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import com.locasport.LocaSport.config.HorarioLocaSport;
import java.util.Optional;

import com.locasport.LocaSport.model.*;
import com.locasport.LocaSport.repository.*;
import com.locasport.LocaSport.Service.CancelamentoService;
import com.locasport.LocaSport.Service.MercadoPagoService;
import com.locasport.LocaSport.Service.PagamentoService;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class PagamentoServiceTest {

    @Mock
    private PagamentoRepository pagamentoRepository;

    @Mock
    private LogPagamentoRepository logPagamentoRepository;

    @Mock
    private PagamentoStatusRepository pagamentoStatusRepository;

    @Mock
    private ReservaRepository reservaRepository;

    @Mock
    private ReservaStatusRepository reservaStatusRepository;

    @Mock
    private LogReservaRepository logReservaRepository;

    @Mock
    private MercadoPagoService mercadoPagoService;

    @Mock
    private CancelamentoService cancelamentos;

    @InjectMocks
    private PagamentoService pagamentoService;

    private Usuario usuario;
    private Reserva reserva;
    private Pagamento pagamento;
    private ReservaStatus statusPendente;

    @BeforeEach
    void configurar() {
        ReflectionTestUtils.setField(pagamentoService, "cancelamentos", cancelamentos);
        var transacao = mock(TransactionTemplate.class);
        lenient().when(transacao.execute(any())).thenAnswer(chamada ->
                chamada.<TransactionCallback<?>>getArgument(0).doInTransaction(mock(TransactionStatus.class)));
        ReflectionTestUtils.setField(pagamentoService, "transacao", transacao);
        usuario = new Usuario();
        usuario.setId(1L);

        statusPendente = new ReservaStatus();
        statusPendente.setDescricao("Pendente");

        reserva = new Reserva();
        reserva.setId(10L);
        reserva.setUsuario(usuario);
        reserva.setStatus(statusPendente);
        reserva.setValor(new BigDecimal("100.00"));

        Arena arena = new Arena();
        arena.setPercentualTaxaReserva(new BigDecimal("20"));

        Quadra quadra = new Quadra();
        quadra.setArena(arena);
        reserva.setQuadra(quadra);

        pagamento = new Pagamento();
        pagamento.setReserva(reserva);
        pagamento.setMetodoPagamento("PIX");
    }

    @Test
    void deveRejeitarPagamentoSemReserva() {
        pagamento.setReserva(null);

        assertThrows(
            IllegalArgumentException.class,
            () -> pagamentoService.salvar(pagamento, usuario)
        );

        verifyNoInteractions(mercadoPagoService);
    }

    @Test
    void deveRejeitarUsuarioSemId() {
        Usuario usuarioInvalido = new Usuario();

        assertThrows(
            IllegalArgumentException.class,
            () -> pagamentoService.salvar(pagamento, usuarioInvalido)
        );

        verifyNoInteractions(mercadoPagoService);
    }

    @Test
    void deveRetornar404QuandoReservaNaoExiste() {
        when(reservaRepository.buscarPorIdComBloqueio(10L))
            .thenReturn(Optional.empty());

        ResponseStatusException erro = assertThrows(
            ResponseStatusException.class,
            () -> pagamentoService.salvar(pagamento, usuario)
        );

        assertEquals(HttpStatus.NOT_FOUND, erro.getStatusCode());
        verifyNoInteractions(mercadoPagoService);
    }

    @Test
    void deveBloquearReservaDeOutroUsuario() {
        Usuario outroUsuario = new Usuario();
        outroUsuario.setId(2L);
        reserva.setUsuario(outroUsuario);

        when(reservaRepository.buscarPorIdComBloqueio(10L))
            .thenReturn(Optional.of(reserva));

        ResponseStatusException erro = assertThrows(
            ResponseStatusException.class,
            () -> pagamentoService.salvar(pagamento, usuario)
        );

        assertEquals(HttpStatus.FORBIDDEN, erro.getStatusCode());
        verifyNoInteractions(mercadoPagoService);
    }

    @Test
    void deveRejeitarReservaQueNaoEstaPendente() {
        ReservaStatus confirmada = new ReservaStatus();
        confirmada.setDescricao("Confirmada");
        reserva.setStatus(confirmada);

        when(reservaRepository.buscarPorIdComBloqueio(10L))
            .thenReturn(Optional.of(reserva));

        assertThrows(
            IllegalArgumentException.class,
            () -> pagamentoService.salvar(pagamento, usuario)
        );

        verifyNoInteractions(mercadoPagoService);
    }

    @Test
    void deveRejeitarPagamentoPendenteDuplicado() {
        when(reservaRepository.buscarPorIdComBloqueio(10L))
            .thenReturn(Optional.of(reserva));
        doReturn(false).when(pagamentoRepository)
            .existsByReserva_IdAndStatus_DescricaoIgnoreCase(10L, "Aprovado");
        doReturn(true).when(pagamentoRepository)
            .existsByReserva_IdAndStatus_DescricaoIgnoreCase(10L, "Pendente");

        var erro = assertThrows(
            ResponseStatusException.class,
            () -> pagamentoService.salvar(pagamento, usuario)
        );
        assertEquals(HttpStatus.CONFLICT, erro.getStatusCode());

        verify(pagamentoRepository, never()).saveAndFlush(any());
        verifyNoInteractions(mercadoPagoService);
    }

    @Test
    void deveRejeitarMetodoDiferenteDePix() {
        pagamento.setMetodoPagamento("CREDITO");

        assertThrows(
            IllegalArgumentException.class,
            () -> pagamentoService.salvar(pagamento, usuario)
        );

        verifyNoInteractions(mercadoPagoService);
    }

	
@Test
void deveCriarPagamentoPixComSucesso() {
    usuario.setEmail("cliente@teste.com");
    var expiracao = java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC).plusMinutes(20);

    when(reservaRepository.buscarPorIdComBloqueio(10L))
            .thenReturn(Optional.of(reserva));

    when(pagamentoRepository
            .existsByReserva_IdAndStatus_DescricaoIgnoreCase(10L, "Pendente"))
            .thenReturn(false);

    when(pagamentoRepository
            .existsByReserva_IdAndStatus_DescricaoIgnoreCase(10L, "Aprovado"))
            .thenReturn(false);

    PagamentoStatus statusPagamento = new PagamentoStatus();
    statusPagamento.setDescricao("Pendente");

    when(pagamentoStatusRepository.findByDescricaoIgnoreCase("Pendente"))
            .thenReturn(Optional.of(statusPagamento));

    when(pagamentoRepository.saveAndFlush(any(Pagamento.class)))
            .thenAnswer(invocacao -> {
                Pagamento p = invocacao.getArgument(0);
                p.setId(50L);
                when(pagamentoRepository.bloquearPorId(50L)).thenReturn(Optional.of(p));
                return p;
            });

    Map<String, Object> respostaPix = Map.of(
    "id", "ORDER-TESTE-123",
    "external_reference", "locasport-pagamento-50", "total_amount", "20.00",
    "transactions", Map.of(
        "payments", List.of(
            Map.of(
                "id", "PAYMENT-TESTE-456",
                "amount", "20.00", "date_of_expiration", expiracao.toString(),
                "payment_method", Map.of(
                    "id", "pix", "type", "bank_transfer",
                    "qr_code", "PIX-COPIA-COLA-TESTE",
                    "qr_code_base64", "BASE64-TESTE"
                )
            )
        )
    )
);

when(mercadoPagoService.criarOrderPix(
        eq(50L),
        eq(new BigDecimal("20.00")),
        eq("cliente@teste.com"),
        eq("locasport-pagamento-50")
)).thenAnswer(invocacao -> respostaPix);

    when(pagamentoRepository.save(any(Pagamento.class)))
            .thenAnswer(invocacao -> invocacao.getArgument(0));

    Pagamento resultado = pagamentoService.salvar(pagamento, usuario);

    assertEquals(0, new BigDecimal("100.00")
            .compareTo(resultado.getValorTotal()));

    assertEquals(0, new BigDecimal("20.00")
            .compareTo(resultado.getValorTaxa()));

    assertEquals(0, new BigDecimal("80.00")
            .compareTo(resultado.getValorRestante()));

    assertEquals("ORDER-TESTE-123", resultado.getMercadoPagoOrderId());
    assertEquals("PAYMENT-TESTE-456", resultado.getMercadoPagoPaymentId());
    assertEquals("PIX-COPIA-COLA-TESTE", resultado.getQrCodePix());
    assertEquals("BASE64-TESTE", resultado.getQrCodeBase64());
    assertEquals(expiracao.toLocalDateTime(), resultado.getDataExpiracao());

    assertEquals("Pendente", resultado.getStatus().getDescricao());
    assertEquals("PIX", resultado.getMetodoPagamento());

    verify(mercadoPagoService).criarOrderPix(
            50L,
            new BigDecimal("20.00"),
            "cliente@teste.com",
            "locasport-pagamento-50"
    );
}

@Test
void deveConfirmarReservaSemTaxaSemCriarPagamento() {
    usuario.setId(1L);

    reserva.setId(10L);
    reserva.setUsuario(usuario);

    Arena arena = new Arena();
    arena.setPercentualTaxaReserva(BigDecimal.ZERO);

    Quadra quadra = new Quadra();
    quadra.setArena(arena);
    reserva.setQuadra(quadra);

    ReservaStatus statusPendente = new ReservaStatus();
    statusPendente.setDescricao("Pendente");
    reserva.setStatus(statusPendente);

    ReservaStatus statusConfirmada = new ReservaStatus();
    statusConfirmada.setDescricao("Confirmada");

    reserva.setData(HorarioLocaSport.hoje().plusDays(1));
    reserva.setHora_Inicio(LocalTime.of(15, 0));
    when(reservaRepository.buscarPorIdComBloqueio(10L))
            .thenReturn(Optional.of(reserva));

    when(reservaStatusRepository.findByDescricaoIgnoreCase("Confirmada"))
            .thenReturn(Optional.of(statusConfirmada));

    when(reservaRepository.save(any(Reserva.class)))
            .thenAnswer(invocacao -> invocacao.getArgument(0));

    Reserva resultado =
            pagamentoService.confirmarReservaSemTaxa(10L, usuario);

    assertEquals("Confirmada", resultado.getStatus().getDescricao());

    verify(reservaRepository).save(reserva);
    verify(logReservaRepository).save(any(LogReserva.class));
    verifyNoInteractions(mercadoPagoService);
    verify(pagamentoRepository).existsByReserva_Id(10L);
    verifyNoMoreInteractions(pagamentoRepository);
}


@Test
void deveCalcularTaxaEArredondarValoresCorretamente() {
    usuario.setEmail("cliente@teste.com");

    reserva.setValor(new BigDecimal("99.99"));

    Arena arena = new Arena();
    arena.setPercentualTaxaReserva(new BigDecimal("15.00"));

    Quadra quadra = new Quadra();
    quadra.setArena(arena);
    reserva.setQuadra(quadra);

    when(reservaRepository.buscarPorIdComBloqueio(10L))
            .thenReturn(Optional.of(reserva));

    when(pagamentoRepository
            .existsByReserva_IdAndStatus_DescricaoIgnoreCase(10L, "Pendente"))
            .thenReturn(false);

    when(pagamentoRepository
            .existsByReserva_IdAndStatus_DescricaoIgnoreCase(10L, "Aprovado"))
            .thenReturn(false);

    PagamentoStatus statusPagamento = new PagamentoStatus();
    statusPagamento.setDescricao("Pendente");

    when(pagamentoStatusRepository.findByDescricaoIgnoreCase("Pendente"))
            .thenReturn(Optional.of(statusPagamento));

    when(pagamentoRepository.saveAndFlush(any(Pagamento.class)))
            .thenAnswer(invocacao -> {
                Pagamento p = invocacao.getArgument(0);
                p.setId(51L);
                when(pagamentoRepository.bloquearPorId(51L)).thenReturn(Optional.of(p));
                return p;
            });

    Map<String, Object> respostaPix = Map.of(
            "id", "ORDER-TESTE-ARREDONDAMENTO",
            "external_reference", "locasport-pagamento-51", "total_amount", "15.00",
            "transactions", Map.of("payments", List.of(Map.of(
                    "id", "PAYMENT-TESTE-ARREDONDAMENTO", "amount", "15.00",
                    "payment_method", Map.of("id", "pix", "type", "bank_transfer", "qr_code", "PIX-TESTE-ARREDONDAMENTO"))))
    );

    when(mercadoPagoService.criarOrderPix(
            eq(51L),
            eq(new BigDecimal("15.00")),
            eq("cliente@teste.com"),
            eq("locasport-pagamento-51")
    )).thenAnswer(invocacao -> respostaPix);

    when(pagamentoRepository.save(any(Pagamento.class)))
            .thenAnswer(invocacao -> invocacao.getArgument(0));

    Pagamento resultado = pagamentoService.salvar(pagamento, usuario);

    assertEquals(0, new BigDecimal("99.99")
            .compareTo(resultado.getValorTotal()));

    assertEquals(0, new BigDecimal("15.00")
            .compareTo(resultado.getValorTaxa()));

    assertEquals(0, new BigDecimal("84.99")
            .compareTo(resultado.getValorRestante()));
}


@Test
void deveConfirmarReservaQuandoSimulacaoEstiverHabilitada() {
    ReflectionTestUtils.setField(pagamentoService, "simulacaoInternaHabilitada", true);
    usuario.setId(1L);

    PagamentoStatus statusPendente = new PagamentoStatus();
    statusPendente.setDescricao("Pendente");

    PagamentoStatus statusAprovado = new PagamentoStatus();
    statusAprovado.setDescricao("Aprovado");

    ReservaStatus statusConfirmada = new ReservaStatus();
    statusConfirmada.setDescricao("Confirmada");

    pagamento.setId(50L);
    pagamento.setReserva(reserva);
    pagamento.setStatus(statusPendente);

    when(pagamentoRepository.findById(50L))
            .thenReturn(Optional.of(pagamento));

    when(reservaRepository.buscarPorIdComBloqueio(10L))
            .thenReturn(Optional.of(reserva));

    when(pagamentoStatusRepository.findByDescricaoIgnoreCase("Aprovado"))
            .thenReturn(Optional.of(statusAprovado));

    when(reservaStatusRepository.findByDescricaoIgnoreCase("Confirmada"))
            .thenReturn(Optional.of(statusConfirmada));

    when(pagamentoRepository.save(any(Pagamento.class)))
            .thenAnswer(invocacao -> invocacao.getArgument(0));

    when(reservaRepository.save(any(Reserva.class)))
            .thenAnswer(invocacao -> invocacao.getArgument(0));

    Pagamento resultado =
            pagamentoService.simularResultado(50L, usuario, true);

    assertEquals("Aprovado", resultado.getStatus().getDescricao());
    assertNotNull(resultado.getDataConfirmacao());
    assertEquals("Confirmada", reserva.getStatus().getDescricao());

    verify(pagamentoRepository).save(pagamento);
    verify(reservaRepository).save(reserva);
}

}
