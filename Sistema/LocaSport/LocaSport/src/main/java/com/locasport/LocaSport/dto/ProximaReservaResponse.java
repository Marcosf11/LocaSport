package com.locasport.LocaSport.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.LocalDate;
import java.time.LocalTime;

public record ProximaReservaResponse(Long id, LocalDate data,
        @JsonProperty("Hora_Inicio") LocalTime inicio,
        @JsonProperty("Hora_Fim") LocalTime fim,
        Cliente usuario, QuadraResumo quadra, ReservaResponse.Status status) {

    public record Cliente(String nome) {}
    public record QuadraResumo(Long id, String descricao) {}

    public ProximaReservaResponse(Long id, LocalDate data, LocalTime inicio, LocalTime fim,
            Long usuarioId, String nome, Long quadraId, String quadraDescricao, Long statusId, String statusDescricao) {
        this(id, data, inicio, fim, usuarioId == null ? null : new Cliente(nome),
                new QuadraResumo(quadraId, quadraDescricao), new ReservaResponse.Status(statusId, statusDescricao));
    }
}
