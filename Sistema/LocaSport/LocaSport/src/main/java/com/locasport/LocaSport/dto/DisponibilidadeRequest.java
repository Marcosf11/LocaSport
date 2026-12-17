package com.locasport.LocaSport.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.locasport.LocaSport.model.Disponibilidade;
import jakarta.validation.Valid;
import jakarta.validation.groups.Default;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.time.LocalTime;

@JsonIgnoreProperties(ignoreUnknown = true)
public record DisponibilidadeRequest(@NotNull(groups = Criacao.class) @Valid QuadraRef quadra,
        @JsonProperty("Dia_semana") @JsonAlias("diaSemana") @NotBlank
        @Pattern(regexp = "(?i)(SEGUNDA_FEIRA|TERCA_FEIRA|QUARTA_FEIRA|QUINTA_FEIRA|SEXTA_FEIRA|SABADO|DOMINGO)",
                message = "Informe um dia da semana válido.") String diaSemana,
        @JsonProperty("Hora_Inicio") @JsonAlias({"horaInicio", "hora_Inicio"}) @NotNull LocalTime inicio,
        @JsonProperty("HoraFim") @JsonAlias("horaFim") @NotNull LocalTime fim,
        @NotNull Boolean disponivel) implements IntervaloHorario {

    public interface Criacao extends Default {}

    public Disponibilidade paraDisponibilidade() {
        var dados = new Disponibilidade();
        dados.setQuadra(quadra == null ? null : quadra.referencia());
        dados.setDiaSemana(diaSemana);
        dados.setHoraInicio(inicio);
        dados.setHoraFim(fim);
        dados.setDisponivel(disponivel);
        return dados;
    }
}
