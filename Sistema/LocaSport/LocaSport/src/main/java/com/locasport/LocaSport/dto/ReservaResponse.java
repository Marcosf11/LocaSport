package com.locasport.LocaSport.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.locasport.LocaSport.model.Reserva;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

public record ReservaResponse(Long id, LocalDate data,
        @JsonProperty("Hora_Inicio") LocalTime inicio,
        @JsonProperty("Hora_Fim") LocalTime fim, BigDecimal valor,
        QuadraRef quadra, Status status, LocalDateTime dataExpiracao) {

    public record Status(Long id, String descricao) {
        static Status de(Reserva r) {
            return r.getStatus() == null ? null : new Status(r.getStatus().getId(), r.getStatus().getDescricao());
        }
    }

    public static ReservaResponse de(Reserva r) {
        return new ReservaResponse(r.getId(), r.getData(), r.getHora_Inicio(), r.getHora_Fim(),
                r.getValor(), QuadraRef.de(r.getQuadra()), Status.de(r), r.getDataExpiracao());
    }
}
