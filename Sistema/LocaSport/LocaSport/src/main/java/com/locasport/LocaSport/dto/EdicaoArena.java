package com.locasport.LocaSport.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record EdicaoArena(@NotBlank @Size(max = 255) String nome,
            @NotBlank @Size(max = 255) String endereco,
            @Size(max = 255) String telefone, @Size(max = 1000) String descricao,
            @NotNull @DecimalMin("-90") @DecimalMax("90") BigDecimal latitude,
            @NotNull @DecimalMin("-180") @DecimalMax("180") BigDecimal longitude,
            @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 2)
            BigDecimal percentualTaxaReserva) {}
