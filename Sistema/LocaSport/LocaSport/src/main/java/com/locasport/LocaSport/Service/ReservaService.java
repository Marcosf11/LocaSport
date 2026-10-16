
package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.model.DiaSemana;
import com.locasport.LocaSport.model.LogReserva;
import com.locasport.LocaSport.model.QuadraStatus;
import com.locasport.LocaSport.model.Reserva;
import com.locasport.LocaSport.model.Tarifa;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.model.ArenaStatus;
import com.locasport.LocaSport.repository.LogReservaRepository;
import com.locasport.LocaSport.repository.ReservaRepository;
import com.locasport.LocaSport.model.ReservaStatus;
import com.locasport.LocaSport.repository.ReservaStatusRepository;
import com.locasport.LocaSport.repository.QuadraRepository;
import com.locasport.LocaSport.Service.DisponibilidadeService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

@Service
public class ReservaService {

    private final ReservaRepository reservaRepository;
    private final LogReservaRepository logReservaRepository;
    private final TarifaService tarifaService;
    private final DisponibilidadeService disponibilidadeService;
    private final ReservaStatusRepository reservaStatusRepository;
    private final QuadraRepository quadraRepository;

    public ReservaService(
            ReservaRepository reservaRepository,
            LogReservaRepository logReservaRepository,
            TarifaService tarifaService,
            DisponibilidadeService disponibilidadeService,
            ReservaStatusRepository reservaStatusRepository,
            QuadraRepository quadraRepository) {

        this.reservaRepository = reservaRepository;
        this.logReservaRepository = logReservaRepository;
        this.tarifaService = tarifaService;
        this.disponibilidadeService = disponibilidadeService;
        this.reservaStatusRepository = reservaStatusRepository;
        this.quadraRepository = quadraRepository;
    }

    @Transactional
    public Reserva salvar(Reserva reserva, Usuario usuario) {

        // 1. Valida a quadra informada
        if (reserva.getQuadra() == null
                || reserva.getQuadra().getId() == null) {
            throw new IllegalArgumentException(
                    "A quadra deve ser informada.");
        }

        // 2. Busca a quadra com bloqueio
        Long quadraId = reserva.getQuadra().getId();

        var quadraBloqueada = quadraRepository
        .buscarPorIdComBloqueio(quadraId)
        .orElseThrow(() -> new IllegalArgumentException(
                "Quadra não encontrada."));

        reserva.setQuadra(quadraBloqueada);
        
        // 2. Verifica se a arena vinculada à quadra está ativa
        if (reserva.getQuadra().getArena() == null
                || reserva.getQuadra().getArena().getStatus() == null
                || reserva.getQuadra().getArena().getStatus().getTipo()
                        != ArenaStatus.Tipo.ATIVA) {
            throw new IllegalArgumentException(
                    "Não é possível reservar uma quadra de uma arena inativa.");
        }


        // 3. Valida a data e o período
        if (reserva.getData() == null
                || reserva.getHora_Inicio() == null
                || reserva.getHora_Fim() == null
                || !reserva.getHora_Fim().isAfter(
                        reserva.getHora_Inicio())) {
            throw new IllegalArgumentException(
                    "Informe uma data e um período válido.");
        }

        disponibilidadeService.validarDisponibilidade(reserva);
        
        // 4. Impede reservas em datas passadas
        if (reserva.getData().isBefore(
                java.time.LocalDate.now())) {
            throw new IllegalArgumentException(
                    "Não é possível reservar em uma data passada.");
        }

        // 5. Calcula o valor com base na tarifa cadastrada
        reserva.setValor(calcularValorReserva(reserva));

        // 6. Verifica conflito com reservas ativas
        boolean existeConflito = reservaRepository.existeConflito(
                reserva.getQuadra().getId(),
                reserva.getData(),
                reserva.getHora_Inicio(),
                reserva.getHora_Fim()
        );

        if (existeConflito) {
                throw new IllegalArgumentException(
                        "A quadra já possui uma reserva nesse horário.");
            }

        // 7. Define o usuário e o status inicial da reserva
        ReservaStatus pendente = reservaStatusRepository
        .findByDescricaoIgnoreCase("Pendente")
        .orElseThrow(() -> new IllegalStateException(
                "Status de reserva Pendente não cadastrado."));

        reserva.setUsuario(usuario);
        reserva.setStatus(pendente);

        BigDecimal percentualTaxa = reserva.getQuadra()
        .getArena()
        .getPercentualTaxaReserva();

        if (percentualTaxa != null
                && percentualTaxa.compareTo(BigDecimal.ZERO) > 0) {
        reserva.setDataExpiracao(LocalDateTime.now().plusMinutes(10));
        } else {
        reserva.setDataExpiracao(null);
        }

        // Salva a reserva
        Reserva reservaSalva = reservaRepository.save(reserva);

        // 8. Registra a auditoria
        LogReserva log = new LogReserva();
        log.setAcao("Criacao");
        log.setData_hora(LocalDateTime.now());
        log.setUsuario(usuario);
        log.setReserva(reservaSalva);

        logReservaRepository.save(log);

        return reservaSalva;
    }

    public BigDecimal calcularValorReserva(
            BigDecimal valorPorHora,
            LocalTime horaInicio,
            LocalTime horaFim) {

        if (valorPorHora == null
                || valorPorHora.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                    "O valor por hora deve ser maior que zero.");
        }

        if (horaInicio == null
                || horaFim == null
                || !horaFim.isAfter(horaInicio)) {
            throw new IllegalArgumentException(
                    "O horário final deve ser posterior ao inicial.");
        }

        long minutos = Duration.between(
                horaInicio, horaFim).toMinutes();

        if (minutos % 60 != 0) {
            throw new IllegalArgumentException(
                    "A duração deve ser em horas completas.");
        }

        long horas = minutos / 60;

        return valorPorHora.multiply(
                BigDecimal.valueOf(horas));
    }

    public Tarifa buscarTarifaDoPeriodo(Reserva reserva) {

        if (reserva.getData() == null
                || reserva.getQuadra() == null
                || reserva.getQuadra().getId() == null
                || reserva.getHora_Inicio() == null
                || reserva.getHora_Fim() == null
                || !reserva.getHora_Fim().isAfter(
                        reserva.getHora_Inicio())) {
            throw new IllegalArgumentException(
                    "Informe a quadra, a data e um período válido.");
        }

        DayOfWeek dia = reserva.getData().getDayOfWeek();

        DiaSemana diaSemana = switch (dia) {
            case MONDAY -> DiaSemana.SEGUNDA_FEIRA;
            case TUESDAY -> DiaSemana.TERCA_FEIRA;
            case WEDNESDAY -> DiaSemana.QUARTA_FEIRA;
            case THURSDAY -> DiaSemana.QUINTA_FEIRA;
            case FRIDAY -> DiaSemana.SEXTA_FEIRA;
            case SATURDAY -> DiaSemana.SABADO;
            case SUNDAY -> DiaSemana.DOMINGO;
        };

        List<Tarifa> tarifas = tarifaService.listarPorQuadraEDia(
                reserva.getQuadra().getId(),
                diaSemana
        );

        return tarifas.stream()
                .filter(tarifa ->
                        !reserva.getHora_Inicio().isBefore(
                                tarifa.getHora_Inicio())
                        && !reserva.getHora_Fim().isAfter(
                                tarifa.getHoraFim()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Nenhuma tarifa cobre todo o período solicitado."));
    }

    public BigDecimal calcularValorReserva(Reserva reserva) {

        Tarifa tarifa = buscarTarifaDoPeriodo(reserva);

        return calcularValorReserva(
                tarifa.getValor(),
                reserva.getHora_Inicio(),
                reserva.getHora_Fim()
        );
    }

    
        @Transactional
        public void cancelarReservasExpiradas() {

        List<Reserva> expiradas =
                reservaRepository.buscarReservasExpiradas(
                        LocalDateTime.now());

        ReservaStatus cancelada = reservaStatusRepository
                .findByDescricaoIgnoreCase("Cancelada")
                .orElseThrow(() -> new IllegalStateException(
                        "Status de reserva Cancelada não cadastrado."));

        for (Reserva reserva : expiradas) {
                reserva.setStatus(cancelada);
                reservaRepository.save(reserva);

                LogReserva log = new LogReserva();
                log.setAcao("ExpiracaoAutomatica");
                log.setData_hora(LocalDateTime.now());
                log.setUsuario(reserva.getUsuario());
                log.setReserva(reserva);

                logReservaRepository.save(log);
        }
        }

}
