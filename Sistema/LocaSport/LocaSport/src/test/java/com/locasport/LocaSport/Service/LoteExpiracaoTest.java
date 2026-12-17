package com.locasport.LocaSport.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LoteExpiracaoTest {
    private final LoteExpiracao lote = new LoteExpiracao();
    private final Logger log = mock(Logger.class);

    @Test void falhaNaBuscaDeReservasNaoImpedeCobrancas() {
        var reservas = mock(ReservaService.class);
        var pagamentos = mock(PagamentoService.class);
        doThrow(new IllegalStateException()).when(reservas).cancelarReservasExpiradas();
        new ReservaExpiracaoScheduler(reservas, pagamentos).verificarReservasExpiradas();
        verify(pagamentos).expirarPagamentosPendentes();
    }

    @Test void falhaDeUmItemNaoInterrompeOsDemais() {
        var ok = new ArrayList<Long>();
        lote.executar((id,p) -> List.of(1L,2L,3L), id -> {
            if (id == 2) throw new IllegalStateException();
            ok.add(id);
        }, log, "teste");
        assertEquals(List.of(1L,3L),ok);
    }

    @Test void loteCheioComFalhasNaoBloqueiaProximosERevisitaPendencias() {
        var vistos = new ArrayList<Long>();
        for (int i=0; i<3; i++) {
            lote.executar((ultimo,p) -> {
                assertEquals(30,p.getPageSize());
                return LongStream.rangeClosed(ultimo+1,31).limit(p.getPageSize()).boxed().toList();
            }, id -> {
                vistos.add(id);
                if (id <= 30) throw new IllegalStateException();
            },log,"teste");
        }
        assertEquals(61,vistos.size());
        assertEquals(31L,vistos.get(30));
        assertEquals(1L,vistos.get(31));
    }

    @Test void reinicioRetomaPeloEstadoPersistido() {
        var vistos = new ArrayList<Long>();
        lote.executar((ultimo,p) -> LongStream.rangeClosed(1,30).boxed().toList(), vistos::add, log,"teste");
        new LoteExpiracao().executar((ultimo,p) -> {
            assertEquals(0L,ultimo);
            return List.of(3L,31L);
        },vistos::add,log,"teste");
        assertEquals(List.of(3L,31L),vistos.subList(30,32));
    }
}
