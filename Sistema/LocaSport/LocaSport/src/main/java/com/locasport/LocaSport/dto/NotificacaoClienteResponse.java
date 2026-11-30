package com.locasport.LocaSport.dto;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

public record NotificacaoClienteResponse(Long id, Long reservaId, String tipo, String titulo,
        String mensagem, Instant dataCriacao, boolean lida) {

    public NotificacaoClienteResponse(Long id, Long reservaId, String tipo, String titulo,
            String mensagem, LocalDateTime dataCriacao, boolean lida) {
        this(id, reservaId, tipo, titulo, mensagem, dataCriacao.toInstant(ZoneOffset.UTC), lida);
    }
}

