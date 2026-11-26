package com.locasport.LocaSport.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

public record ReservaPainelResponse(
        Long id,
        LocalDate data,
        LocalTime inicio,
        LocalTime fim,
        String arena,
        String quadra,
        String cliente,
        String status,
        BigDecimal valor,
        boolean taxaPaga
) {}
