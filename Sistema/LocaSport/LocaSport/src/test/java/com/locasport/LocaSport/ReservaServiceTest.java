
package com.locasport.LocaSport;

import com.locasport.LocaSport.Service.ReservaService;
import com.locasport.LocaSport.Service.PagamentoService;
import com.locasport.LocaSport.Service.BloqueioQuadraService;
import com.locasport.LocaSport.model.Arena;
import com.locasport.LocaSport.model.ArenaStatus;
import com.locasport.LocaSport.model.DiaSemana;
import com.locasport.LocaSport.model.Quadra;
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
    private PagamentoService pagamentoService;

    @Mock
    private Clock relogio;

    @InjectMocks
    private ReservaService reservaService;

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

        when(reservaRepository.buscarReservasExpiradas(any(LocalDateTime.class)))
                .thenReturn(List.of(reserva));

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
    when(reservaStatusRepository.findByDescricaoIgnoreCase("Cancelada"))
            .thenReturn(Optional.of(new ReservaStatus()));

    when(reservaRepository.buscarReservasExpiradas(any(LocalDateTime.class)))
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
        when(tarifaService.listarHorariosDeInicio(1L, DiaSemana.QUINTA_FEIRA, 1))
                .thenReturn(List.of(LocalTime.of(14, 0), LocalTime.of(15, 0), LocalTime.of(16, 0),
                        LocalTime.of(17, 0), LocalTime.of(18, 0)));

        assertEquals(List.of(LocalTime.of(15, 0), LocalTime.of(16, 0), LocalTime.of(17, 0),
                LocalTime.of(18, 0)), reservaService.listarHorariosDisponiveis(1L, data, 1));
    }

    @Test
    void usaDataDaArenaQuandoEmUtcJaVirouODia() {
        when(relogio.instant()).thenReturn(Instant.parse("2026-11-27T02:30:00Z"));

        reservaService.buscarProximasReservas(1L);

        verify(reservaRepository).buscarProximasReservasPorAdministrador(
                1L, LocalDate.of(2026, 11, 26), LocalTime.of(23, 30));
    }

    @Test
    void cancelaAntesDoInicioLocalERegistraAuditoriaEmUtc() {
        when(relogio.instant()).thenReturn(Instant.parse("2026-11-26T17:39:00Z"));
        Usuario cliente = new Usuario();
        cliente.setId(2L);
        Reserva reserva = new Reserva();
        reserva.setUsuario(cliente);
        reserva.setData(LocalDate.of(2026, 11, 26));
        reserva.setHora_Inicio(LocalTime.of(15, 0));
        ReservaStatus pendente = new ReservaStatus();
        pendente.setDescricao("Pendente");
        reserva.setStatus(pendente);
        when(reservaRepository.buscarPorIdComBloqueio(1L)).thenReturn(Optional.of(reserva));
        when(reservaStatusRepository.findByDescricaoIgnoreCase("Cancelada"))
                .thenReturn(Optional.of(new ReservaStatus()));

        reservaService.cancelarReserva(1L, cliente);

        verify(logReservaRepository).save(argThat(log ->
                "CancelamentoSemAntecedencia24h".equals(log.getAcao())
                && LocalDateTime.parse("2026-11-26T17:39:00").equals(log.getData_hora())));
    }
}
