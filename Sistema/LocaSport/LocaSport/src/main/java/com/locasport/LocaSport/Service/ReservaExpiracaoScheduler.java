package com.locasport.LocaSport.Service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component 
public class ReservaExpiracaoScheduler {
    private final ReservaService reservaService;

    public ReservaExpiracaoScheduler(ReservaService reservaService) {
        this.reservaService = reservaService;
    }

    @Scheduled(fixedRate = 60000)
    public void verificarReservasExpiradas() {
        reservaService.cancelarReservasExpiradas();
    }
}
