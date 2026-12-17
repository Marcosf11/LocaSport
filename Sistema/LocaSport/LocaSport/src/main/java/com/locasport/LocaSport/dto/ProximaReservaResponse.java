package com.locasport.LocaSport.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.locasport.LocaSport.model.Reserva;
import java.time.LocalDate;
import java.time.LocalTime;

public record ProximaReservaResponse(Long id, LocalDate data,
        @JsonProperty("Hora_Inicio") LocalTime inicio,
        @JsonProperty("Hora_Fim") LocalTime fim,
        Cliente usuario, QuadraResumo quadra, ReservaResponse.Status status) {

    public record Cliente(String nome) {}
    public record QuadraResumo(Long id, String descricao) {}

    public static ProximaReservaResponse de(Reserva r) {
        var cliente = r.getUsuario();
        var quadra = r.getQuadra();
        return new ProximaReservaResponse(r.getId(), r.getData(), r.getHora_Inicio(), r.getHora_Fim(),
                cliente == null ? null : new Cliente(cliente.getNome()),
                quadra == null ? null : new QuadraResumo(quadra.getId(), quadra.getDescricao()),
                ReservaResponse.Status.de(r));
    }
}
