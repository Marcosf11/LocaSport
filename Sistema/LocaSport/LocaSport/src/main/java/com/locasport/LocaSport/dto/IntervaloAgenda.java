package com.locasport.LocaSport.dto;

import java.time.LocalTime;

public record IntervaloAgenda(LocalTime inicio, LocalTime fim) {
    public boolean sobrepoe(LocalTime de, LocalTime ate) {
        return inicio.isBefore(ate) && fim.isAfter(de);
    }

    public boolean cobre(LocalTime de, LocalTime ate) {
        return !de.isBefore(inicio) && !ate.isAfter(fim);
    }
}
