
package com.locasport.LocaSport;

import com.locasport.LocaSport.Service.ReservaService;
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

import java.time.LocalDateTime;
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

    @InjectMocks
    private ReservaService reservaService;

    @Test
    void deveCancelarReservaExpiradaERegistrarLog() {
        Reserva reserva = new Reserva();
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
                && log.getReserva() == reserva
        ));
    }

@Test
void naoDeveFazerNadaQuandoNaoExistiremReservasExpiradas() {
    when(reservaStatusRepository.findByDescricaoIgnoreCase("Cancelada"))
            .thenReturn(Optional.of(new ReservaStatus()));

    when(reservaRepository.buscarReservasExpiradas(any(LocalDateTime.class)))
            .thenReturn(List.of());

    reservaService.cancelarReservasExpiradas();

    verify(reservaRepository, never()).save(any(Reserva.class));
    verify(logReservaRepository, never()).save(any(LogReserva.class));
}

}
