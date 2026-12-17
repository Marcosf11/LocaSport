package com.locasport.LocaSport.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.locasport.LocaSport.model.Reserva;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.locasport.LocaSport.config.HorarioLocaSport;
import jakarta.validation.constraints.AssertTrue;
import java.time.LocalDate;
import java.time.LocalTime;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ReservaRequest(@NotNull @Valid QuadraRef quadra, @NotNull LocalDate data,
        @JsonProperty("Hora_Inicio") @JsonAlias("hora_Inicio") @NotNull LocalTime inicio,
        @JsonProperty("Hora_Fim") @JsonAlias("hora_Fim") @NotNull LocalTime fim) implements IntervaloHorario {

    @JsonIgnore
    @AssertTrue(message = "Informe uma reserva com início futuro.")
    public boolean isInicioFuturo() {
        return data == null || inicio == null || data.atTime(inicio).isAfter(HorarioLocaSport.agoraLocal());
    }

    public Reserva paraReserva() {
        var reserva = new Reserva();
        reserva.setQuadra(quadra == null ? null : quadra.referencia());
        reserva.setData(data);
        reserva.setHora_Inicio(inicio);
        reserva.setHora_Fim(fim);
        return reserva;
    }
}
