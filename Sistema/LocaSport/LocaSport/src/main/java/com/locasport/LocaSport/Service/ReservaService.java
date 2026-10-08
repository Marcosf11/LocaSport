package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.repository.LogReservaRepository;
import com.locasport.LocaSport.model.LogReserva;
import com.locasport.LocaSport.model.Reserva;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.ReservaRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
public class ReservaService {
    private final ReservaRepository reservaRepository;
    private final LogReservaRepository logReservaRepository;


public ReservaService(ReservaRepository reservaRepository, LogReservaRepository logReservaRepository) {
    this.reservaRepository = reservaRepository;
    this.logReservaRepository = logReservaRepository;
}

public Reserva salvar(Reserva reserva, Usuario usuario) {
    Reserva reservaSalva = reservaRepository.save(reserva);

    LogReserva log = new LogReserva();
    log.setAcao("Criacao");
    log.setData_hora(LocalDateTime.now());
    log.setUsuario(usuario);
    log.setReserva(reservaSalva);

    logReservaRepository.save(log);

    return reservaSalva;
    }
}