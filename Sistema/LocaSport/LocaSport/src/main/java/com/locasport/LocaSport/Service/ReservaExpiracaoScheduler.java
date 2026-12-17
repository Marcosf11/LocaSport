package com.locasport.LocaSport.Service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


@Component 
public class ReservaExpiracaoScheduler {
    private static final Logger log = LoggerFactory.getLogger(ReservaExpiracaoScheduler.class);
    private final ReservaService reservaService;
    private final PagamentoService pagamentoService;
    public ReservaExpiracaoScheduler(ReservaService reservaService, PagamentoService pagamentoService) {
        this.reservaService = reservaService;
        this.pagamentoService = pagamentoService;
    }

    @Scheduled(fixedRate = 60000)
    public void verificarReservasExpiradas() {
        executar("reservas", reservaService::cancelarReservasExpiradas);
        executar("pagamentos", pagamentoService::expirarPagamentosPendentes);
    }

    private void executar(String etapa, Runnable tarefa) {
        try {
            tarefa.run();
        } catch (RuntimeException erro) {
            log.warn("Falha ao buscar {} para expiração ({}).", etapa, erro.getClass().getSimpleName());
        }
    }
}
