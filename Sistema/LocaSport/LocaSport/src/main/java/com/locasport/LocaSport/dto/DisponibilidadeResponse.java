package com.locasport.LocaSport.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.locasport.LocaSport.model.Disponibilidade;
import java.time.LocalTime;

public record DisponibilidadeResponse(Long id, QuadraRef quadra,
        @JsonProperty("Dia_semana") String diaSemana,
        @JsonProperty("Hora_Inicio") LocalTime inicio,
        @JsonProperty("HoraFim") LocalTime fim,
        boolean disponivel) {

    public static DisponibilidadeResponse de(Disponibilidade dados) {
        return new DisponibilidadeResponse(dados.getId(), QuadraRef.de(dados.getQuadra()),
                dados.getDiaSemana(), dados.getHoraInicio(), dados.getHoraFim(), dados.isDisponivel());
    }
}
