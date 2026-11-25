import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.DayOfWeek;
import java.util.List;

import org.springframework.transaction.annotation.Transactional;
@Transactional(readOnly = true)
public List<LocalTime> listarHorariosDisponiveis(
        Long quadraId,
        LocalDate data,
        int duracaoHoras) {

        if (quadraId == null) {
                throw new IllegalArgumentException(
                        "A quadra deve ser informada.");
        }

        if (data == null) {
                throw new IllegalArgumentException(
                        "A data deve ser informada.");
        }

        if (duracaoHoras <= 0) {
                throw new IllegalArgumentException(
                        "A duração deve ser maior que zero.");
        }

        if (data.isBefore(LocalDate.now())) {
                throw new IllegalArgumentException(
                        "Não é possível consultar horários de uma data passada.");
        }

        var quadra = quadraRepository.findById(quadraId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Quadra não encontrada."));

        if (quadra.getArena() == null
                || quadra.getArena().getStatus() == null
                || quadra.getArena().getStatus().getTipo()
                != ArenaStatus.Tipo.ATIVA) {

                throw new IllegalArgumentException(
                        "Não é possível consultar horários de uma arena inativa.");
        }

        DayOfWeek dia = data.getDayOfWeek();

        DiaSemana diaSemana = switch (dia) {
                case MONDAY -> DiaSemana.SEGUNDA_FEIRA;
                case TUESDAY -> DiaSemana.TERCA_FEIRA;
                case WEDNESDAY -> DiaSemana.QUARTA_FEIRA;
                case THURSDAY -> DiaSemana.QUINTA_FEIRA;
                case FRIDAY -> DiaSemana.SEXTA_FEIRA;
                case SATURDAY -> DiaSemana.SABADO;
                case SUNDAY -> DiaSemana.DOMINGO;
        };

        List<LocalTime> horariosCandidatos =
                tarifaService.listarHorariosDeInicio(
                        quadraId,
                        diaSemana,
                        duracaoHoras);

        List<LocalTime> horariosDisponiveis =
                new java.util.ArrayList<>();

        for (LocalTime inicio : horariosCandidatos) {

                LocalTime fim = inicio.plusHours(duracaoHoras);

                // Não oferece horários que já começaram.
                if (data.equals(LocalDate.now())
                        && !LocalDateTime.of(data, inicio)
                        .isAfter(LocalDateTime.now())) {
                        continue;
                }

                Reserva reservaTeste = new Reserva();

                reservaTeste.setQuadra(quadra);
                reservaTeste.setData(data);
                reservaTeste.setHora_Inicio(inicio);
                reservaTeste.setHora_Fim(fim);

                try {
                        // Verifica se o horário está dentro da disponibilidade.
                        disponibilidadeService.validarDisponibilidade(
                                reservaTeste);

                        // Verifica se existe bloqueio na quadra.
                        bloqueioQuadraService.validarBloqueio(
                                reservaTeste);

                        // Verifica se existe outra reserva no período.
                        boolean existeConflito = reservaRepository.existeConflito(
                                quadraId,
                                data,
                                inicio,
                                fim);

                        if (!existeConflito) {
                                horariosDisponiveis.add(inicio);
                        }

                } catch (IllegalArgumentException e) {
                        // Horário indisponível, bloqueado ou fora da tarifa.
                }
        }

        return horariosDisponiveis;
}
