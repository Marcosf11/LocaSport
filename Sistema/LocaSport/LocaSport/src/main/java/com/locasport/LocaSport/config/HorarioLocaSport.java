package com.locasport.LocaSport.config;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class HorarioLocaSport {
    public static final ZoneId FUSO_ARENAS = ZoneId.of("America/Sao_Paulo");

    @Bean
    Clock relogioSistema() {
        return Clock.systemUTC();
    }

    public static LocalDate hoje() {
        return agoraLocal().toLocalDate();
    }

    public static LocalDateTime agoraLocal() {
        return emHorarioLocal(Instant.now());
    }

    public static LocalDateTime agoraUtc() {
        return emUtc(Instant.now());
    }

    public static LocalDateTime emHorarioLocal(Instant instante) {
        return LocalDateTime.ofInstant(instante, FUSO_ARENAS);
    }

    public static LocalDateTime emUtc(Instant instante) {
        return LocalDateTime.ofInstant(instante, ZoneOffset.UTC);
    }
}
