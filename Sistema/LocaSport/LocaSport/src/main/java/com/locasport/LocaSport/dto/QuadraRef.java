package com.locasport.LocaSport.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import com.locasport.LocaSport.model.Quadra;

@JsonIgnoreProperties(ignoreUnknown = true)
public record QuadraRef(@NotNull @Positive Long id) {
    public static QuadraRef de(Quadra quadra) {
        return quadra == null ? null : new QuadraRef(quadra.getId());
    }

    public Quadra referencia() {
        var quadra = new Quadra();
        quadra.setId(id);
        return quadra;
    }
}
