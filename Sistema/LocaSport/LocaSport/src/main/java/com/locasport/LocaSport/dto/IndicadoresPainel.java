package com.locasport.LocaSport.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class IndicadoresPainel {
    private IndicadoresPainel() {}

    public record Estrutura(long arenas, long arenasAtivas, long arenasInativas,
            long total, long ativas, long inativas, long interditadas) {}

    public record Dia(LocalDate data, long total) {}

    public record Reservas(long hoje, long pendentes, long proximas, List<Dia> semana) {}

    public record Financeiro(long total, long confirmadas, long pendentes, long canceladas,
            BigDecimal locacoesPrevistas, BigDecimal taxasRecebidas, BigDecimal taxasEstornadas,
            BigDecimal recebimentosExcedentes, BigDecimal estornosExcedentesPendentes,
            BigDecimal estornosExcedentesConfirmados, BigDecimal recebimentosEmRevisao,
            BigDecimal taxasRetidas) {}
}
