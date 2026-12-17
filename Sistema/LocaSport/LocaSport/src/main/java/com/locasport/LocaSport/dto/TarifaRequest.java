package com.locasport.LocaSport.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.locasport.LocaSport.model.DiaSemana;
import com.locasport.LocaSport.model.Tarifa;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.time.LocalTime;

@JsonIgnoreProperties(ignoreUnknown = true)
public record TarifaRequest(@NotNull @Valid QuadraRef quadra,
        @JsonAlias("Dia_semana") @NotNull DiaSemana diaSemana,
        @JsonProperty("Hora_Inicio") @JsonAlias({"horaInicio", "hora_Inicio"}) @NotNull LocalTime inicio,
        @JsonProperty("HoraFim") @JsonAlias("horaFim") @NotNull LocalTime fim,
        @JsonProperty("Valor") @JsonAlias("valor") @NotNull @Positive BigDecimal valor) implements IntervaloHorario {

    public Tarifa paraTarifa() {
        var dados = new Tarifa();
        dados.setQuadra(quadra == null ? null : quadra.referencia());
        dados.setDiaSemana(diaSemana);
        dados.setHora_Inicio(inicio);
        dados.setHoraFim(fim);
        dados.setValor(valor);
        return dados;
    }
}
