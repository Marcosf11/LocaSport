package com.locasport.LocaSport.dto;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public record AgendaPainelResponse(List<QuadraOpcao> quadras, Long quadraId, List<Dia> dias) {
    public record QuadraOpcao(Long id, String nome, Long arenaId, String arena) {}
    public record Dia(LocalDate data, List<Evento> eventos) {}
    public record Evento(String tipo, LocalTime inicio, LocalTime fim, String descricao, String status, Long reservaId) {
        public Evento(String tipo, LocalTime inicio, LocalTime fim, String descricao, String status) {
            this(tipo, inicio, fim, descricao, status, null);
        }
    }
}
