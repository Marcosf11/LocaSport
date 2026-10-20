package com.locasport.LocaSport.Service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import com.locasport.LocaSport.Service.ReservaService;
import com.locasport.LocaSport.Service.PagamentoService;


@Component 
public class ReservaExpiracaoScheduler {
    private final ReservaService reservaService;
    private final PagamentoService pagamentoService;
    public ReservaExpiracaoScheduler(ReservaService reservaService, PagamentoService pagamentoService) {
        this.reservaService = reservaService;
        this.pagamentoService = pagamentoService;
    }

    @Scheduled(fixedRate = 60000)
    public void verificarReservasExpiradas() {
        reservaService.cancelarReservasExpiradas();
        pagamentoService.expirarPagamentosPendentes();
    }
}
