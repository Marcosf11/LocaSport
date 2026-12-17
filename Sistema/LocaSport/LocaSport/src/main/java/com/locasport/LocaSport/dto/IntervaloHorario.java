package com.locasport.LocaSport.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import java.time.LocalTime;

public interface IntervaloHorario {
    LocalTime inicio();
    LocalTime fim();

    @JsonIgnore
    @AssertTrue(message = "O horário final deve ser posterior ao inicial.")
    default boolean isIntervaloValido() {
        return inicio() == null || fim() == null || fim().isAfter(inicio());
    }
}
