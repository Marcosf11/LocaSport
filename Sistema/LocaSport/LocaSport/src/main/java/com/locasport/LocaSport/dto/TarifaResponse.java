package com.locasport.LocaSport.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.locasport.LocaSport.model.DiaSemana;
import com.locasport.LocaSport.model.Tarifa;
import java.math.BigDecimal;
import java.time.LocalTime;

public record TarifaResponse(Long id, QuadraRef quadra,
        DiaSemana diaSemana,
        @JsonProperty("Hora_Inicio") LocalTime inicio,
        @JsonProperty("HoraFim") LocalTime fim,
        @JsonProperty("Valor") BigDecimal valor) {

    public static TarifaResponse de(Tarifa dados) {
        return new TarifaResponse(dados.getId(), QuadraRef.de(dados.getQuadra()),
                dados.getDiaSemana(), dados.getHora_Inicio(), dados.getHoraFim(), dados.getValor());
    }
}
