
package com.locasport.LocaSport;

import com.locasport.LocaSport.dto.IntervaloAgenda;
import com.locasport.LocaSport.Service.ReservaService;
import com.locasport.LocaSport.Service.CancelamentoService;
import com.locasport.LocaSport.Service.BloqueioQuadraService;
import com.locasport.LocaSport.model.Arena;
import com.locasport.LocaSport.model.ArenaStatus;
import com.locasport.LocaSport.model.DiaSemana;
import com.locasport.LocaSport.model.Quadra;
import com.locasport.LocaSport.model.Tarifa;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.PagamentoRepository;
import com.locasport.LocaSport.model.LogReserva;
import com.locasport.LocaSport.model.Reserva;
import com.locasport.LocaSport.model.ReservaStatus;
import com.locasport.LocaSport.repository.LogReservaRepository;
import com.locasport.LocaSport.repository.ReservaRepository;
import com.locasport.LocaSport.repository.ReservaStatusRepository;
import com.locasport.LocaSport.repository.QuadraRepository;
import com.locasport.LocaSport.Service.TarifaService;
import com.locasport.LocaSport.Service.DisponibilidadeService;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
class ReservaServiceTest {

    @Mock
    private ReservaRepository reservaRepository;

    @Mock
    private LogReservaRepository logReservaRepository;

    @Mock
    private TarifaService tarifaService;

    @Mock
    private DisponibilidadeService disponibilidadeService;

    @Mock
    private ReservaStatusRepository reservaStatusRepository;

    @Mock
    private QuadraRepository quadraRepository;

    @Mock
    private BloqueioQuadraService bloqueioQuadraService;

    @Mock
    private PagamentoRepository pagamentoRepository;

    @Mock
    private CancelamentoService cancelamentos;

    @Mock
    private Clock relogio;

    @Mock
    private com.locasport.LocaSport.Service.PagamentoService conciliacaoPagamentos;

    @Mock
    private org.springframework.transaction.support.TransactionTemplate transacao;

    @InjectMocks
    private ReservaService reservaService;

    @Test
    void exigeUmaUnicaTarifaValidaQueCubraTodaAReserva() {
        var quadra = new Quadra();
        quadra.setId(1L);
        var reserva = new Reserva();
        reserva.setQuadra(quadra);
        reserva.setData(LocalDate.of(2030, 1, 7));
        reserva.setHora_Inicio(LocalTime.of(9, 0));
        reserva.setHora_Fim(LocalTime.of(11, 0));
        var integral = tarifa(8, 12, true);
        when(tarifaService.listarPorQuadraEDia(1L, DiaSemana.SEGUNDA_FEIRA))
                .thenReturn(List.of(integral, tarifa(8, 12, false), new Tarifa()),
                        List.of(tarifa(8, 10, true), tarifa(10, 12, true)),
                        List.of(integral, tarifa(9, 11, true)));
        assertEquals(new BigDecimal("160.00"), reservaService.calcularValorReserva(reserva));
        assertTrue(assertThrows(IllegalArgumentException.class, () -> reservaService.calcularValorReserva(reserva))
                .getMessage().contains("Nenhuma tarifa"));
        assertEquals(HttpStatus.CONFLICT,
                assertThrows(ResponseStatusException.class, () -> reservaService.calcularValorReserva(reserva))
                        .getStatusCode());
    }

    @Test
    void rejeitaTotalQueUltrapassaADimensaoMonetariaDaReserva() {
        var valorPorHora = new BigDecimal("6e35");
        assertEquals(0, valorPorHora.compareTo(
                reservaService.calcularValorReserva(valorPorHora, LocalTime.NOON, LocalTime.of(13, 0))));
        assertThrows(IllegalArgumentException.class, () ->
                reservaService.calcularValorReserva(valorPorHora, LocalTime.NOON, LocalTime.of(14, 0)));
    }

    private Tarifa tarifa(int inicio, int fim, boolean ativa) {
        var tarifa = new Tarifa();
        tarifa.setDiaSemana(DiaSemana.SEGUNDA_FEIRA);
        tarifa.setHora_Inicio(LocalTime.of(inicio, 0));
        tarifa.setHoraFim(LocalTime.of(fim, 0));
        tarifa.setValor(new BigDecimal("80.00"));
        tarifa.setFlAtivo(ativa);
        return tarifa;
    }

    @Test
    void deveCancelarReservaExpiradaERegistrarLog() {
        when(relogio.instant()).thenReturn(Instant.parse("2026-11-26T17:39:00Z"));
        Reserva reserva = new Reserva();
        reserva.setId(1L);
        ReservaStatus pendente = new ReservaStatus();
        pendente.setDescricao("Pendente");
        reserva.setStatus(pendente);
        reserva.setDataExpiracao(LocalDateTime.parse("2026-11-26T17:38:00"));
        when(reservaRepository.buscarPorIdComBloqueio(1L)).thenReturn(Optional.of(reserva));
        ReservaStatus cancelada = new ReservaStatus();

        when(reservaRepository.buscarIdsReservasExpiradas(any(LocalDateTime.class), eq(0L), any()))
                .thenReturn(List.of(1L));
        org.springframework.test.util.ReflectionTestUtils.setField(reservaService, "transacao", transacao);
        org.springframework.test.util.ReflectionTestUtils.setField(reservaService, "conciliacaoPagamentos", conciliacaoPagamentos);
        doAnswer(chamada -> {
            chamada.<java.util.function.Consumer<org.springframework.transaction.TransactionStatus>>getArgument(0)
                    .accept(mock(org.springframework.transaction.TransactionStatus.class));
            return null;
        }).when(transacao).executeWithoutResult(any());

        when(reservaStatusRepository.findByDescricaoIgnoreCase("Cancelada"))
                .thenReturn(Optional.of(cancelada));

        reservaService.cancelarReservasExpiradas();

        assertEquals(cancelada, reserva.getStatus());

        verify(reservaRepository).save(reserva);

        verify(logReservaRepository).save(argThat(log ->
                "ExpiracaoAutomatica".equals(log.getAcao())
                && LocalDateTime.parse("2026-11-26T17:39:00").equals(log.getData_hora())
                && log.getReserva() == reserva
        ));
    }

@Test
void naoDeveFazerNadaQuandoNaoExistiremReservasExpiradas() {
    when(relogio.instant()).thenReturn(Instant.parse("2026-11-26T17:39:00Z"));

    when(reservaRepository.buscarIdsReservasExpiradas(any(LocalDateTime.class), eq(0L), any()))
            .thenReturn(List.of());

    reservaService.cancelarReservasExpiradas();

    verify(reservaRepository, never()).save(any(Reserva.class));
    verify(logReservaRepository, never()).save(any(LogReserva.class));
}


    @Test
    void mostraHorariosAPartirDasQuinzeQuandoSaoQuatorzeETrintaENoveEmUberlandia() {
        when(relogio.instant()).thenReturn(Instant.parse("2026-11-26T17:39:00Z"));
        LocalDate data = LocalDate.of(2026, 11, 26);
        Quadra quadra = new Quadra();
        quadra.setId(1L);
        Arena arena = new Arena();
        ArenaStatus ativa = new ArenaStatus();
        ativa.setDescricao("Ativa");
        arena.setStatus(ativa);
        quadra.setArena(arena);
        when(quadraRepository.findById(1L)).thenReturn(Optional.of(quadra));
        when(disponibilidadeService.intervalosDoDia(1L, "QUINTA_FEIRA"))
                .thenReturn(List.of(new IntervaloAgenda(LocalTime.MIN, LocalTime.MAX)));
        when(tarifaService.listarHorariosDeInicio(1L, DiaSemana.QUINTA_FEIRA, 1))
                .thenReturn(List.of(LocalTime.of(14, 0), LocalTime.of(15, 0), LocalTime.of(16, 0),
                        LocalTime.of(17, 0), LocalTime.of(18, 0)));

        assertEquals(List.of(LocalTime.of(15, 0), LocalTime.of(16, 0), LocalTime.of(17, 0),
                LocalTime.of(18, 0)), reservaService.listarHorariosDisponiveis(1L, data, 1));
    }

    @Test
    void usaDataDaArenaQuandoEmUtcJaVirouODia() {
        when(relogio.instant()).thenReturn(Instant.parse("2026-11-27T02:30:00Z"));

        reservaService.buscarProximasReservas(1L, org.springframework.data.domain.PageRequest.of(0, 25));

        verify(reservaRepository).buscarProximasReservasPorAdministrador(
                1L, LocalDate.of(2026, 11, 26), LocalTime.of(23, 30), org.springframework.data.domain.PageRequest.of(0, 25));
    }

    @Test
    void delegaCancelamentoParaOMesmoServicoDaRotaPublica() {
        Usuario cliente = new Usuario();
        cliente.setId(2L);
        Reserva reserva = new Reserva();
        when(cancelamentos.cancelar(1L, cliente)).thenReturn(reserva);

        assertEquals(reserva, reservaService.cancelarReserva(1L, cliente));
        verify(cancelamentos).cancelar(1L, cliente);
    }
}
