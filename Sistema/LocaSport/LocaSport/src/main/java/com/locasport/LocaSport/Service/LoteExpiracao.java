package com.locasport.LocaSport.Service;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

// O cursor apenas alterna a prioridade. A elegibilidade continua persistida no banco.
final class LoteExpiracao {
    private static final Pageable LOTE = PageRequest.of(0, 30);
    private long ultimo;

    void executar(BiFunction<Long, Pageable, List<Long>> buscar, Consumer<Long> processar, Logger log, String tipo) {
        var ids = buscar.apply(ultimo, LOTE);
        if (ids.isEmpty() && ultimo != 0) ids = buscar.apply(0L, LOTE);
        ultimo = ids.size() < LOTE.getPageSize() ? 0 : ids.getLast();
        int falhas = 0;
        for (Long id : ids) {
            try {
                processar.accept(id);
            } catch (RuntimeException erro) {
                if (++falhas == 1) {
                    log.warn("Falha na expiração de {} #{} ({}). O lote continuará.", tipo, id, erro.getClass().getSimpleName());
                }
            }
        }
    }
}
