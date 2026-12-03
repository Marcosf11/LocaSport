
package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.config.HorarioLocaSport;
import com.locasport.LocaSport.model.DiaSemana;
import com.locasport.LocaSport.model.LogPagamento;
import com.locasport.LocaSport.model.LogReserva;
import com.locasport.LocaSport.model.Pagamento;
import com.locasport.LocaSport.model.Reserva;
import com.locasport.LocaSport.model.Tarifa;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.model.ArenaStatus;
import com.locasport.LocaSport.model.ReservaStatus;
import com.locasport.LocaSport.model.QuadraStatus;

import com.locasport.LocaSport.repository.LogReservaRepository;
import com.locasport.LocaSport.repository.LogPagamentoRepository;
import com.locasport.LocaSport.repository.PagamentoRepository;
import com.locasport.LocaSport.repository.ReservaRepository;
import com.locasport.LocaSport.repository.ReservaStatusRepository;
import com.locasport.LocaSport.repository.QuadraRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import com.locasport.LocaSport.dto.ReservaPainelResponse;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class ReservaService {

        private final Clock relogio;
        private final ReservaRepository reservaRepository;
        private final LogReservaRepository logReservaRepository;
        private final TarifaService tarifaService;
        private final DisponibilidadeService disponibilidadeService;
        private final ReservaStatusRepository reservaStatusRepository;
        private final QuadraRepository quadraRepository;
        private final PagamentoRepository pagamentoRepository;
        private final PagamentoService pagamentoService;
        private final LogPagamentoRepository logPagamentoRepository;
        private final BloqueioQuadraService bloqueioQuadraService;

        public ReservaService(
                ReservaRepository reservaRepository,
                LogReservaRepository logReservaRepository,
                TarifaService tarifaService,
                DisponibilidadeService disponibilidadeService,
                ReservaStatusRepository reservaStatusRepository,
                QuadraRepository quadraRepository,
                PagamentoRepository pagamentoRepository,
                LogPagamentoRepository logPagamentoRepository,
                BloqueioQuadraService bloqueioQuadraService,
                Clock relogio,
                PagamentoService pagamentoService) {

                this.relogio = relogio;
                this.pagamentoService = pagamentoService;

                this.reservaRepository = reservaRepository;
                this.logReservaRepository = logReservaRepository;
                this.tarifaService = tarifaService;
                this.disponibilidadeService = disponibilidadeService;
                this.reservaStatusRepository = reservaStatusRepository;
                this.quadraRepository = quadraRepository;
                this.pagamentoRepository = pagamentoRepository;
                this.logPagamentoRepository = logPagamentoRepository;
                this.bloqueioQuadraService = bloqueioQuadraService;
        }

        @Transactional
        public Reserva salvar(Reserva reserva, Usuario usuario) {

                if (reserva.getQuadra() == null
                        || reserva.getQuadra().getId() == null) {
                        throw new IllegalArgumentException(
                                "A quadra deve ser informada.");
                }

                Long quadraId = reserva.getQuadra().getId();

                var quadraBloqueada = quadraRepository
                        .buscarPorIdComBloqueio(quadraId)
                        .orElseThrow(() -> new IllegalArgumentException(
                                "Quadra não encontrada."));

                reserva.setQuadra(quadraBloqueada);

                if (reserva.getQuadra().getStatus() != null && reserva.getQuadra().getStatus().getTipo()
                        == QuadraStatus.Tipo.INTERDITADA) {
                        throw new IllegalArgumentException("Esta quadra está interditada.");
                }
                if (reserva.getQuadra().isExcluida()) {
                        throw new IllegalArgumentException("Esta quadra foi excluída.");
                }

                if (reserva.getQuadra().getArena() == null
                        || reserva.getQuadra().getArena().getStatus() == null
                        || reserva.getQuadra().getArena().getStatus().getTipo()
                        != ArenaStatus.Tipo.ATIVA) {
                        throw new IllegalArgumentException(
                                "Não é possível reservar uma quadra de uma arena inativa.");
                }

                if (reserva.getData() == null
                        || reserva.getHora_Inicio() == null
                        || reserva.getHora_Fim() == null
                        || !reserva.getHora_Fim().isAfter(
                        reserva.getHora_Inicio())) {
                        throw new IllegalArgumentException(
                                "Informe uma data e um período válido.");
                }

                Instant instante = relogio.instant();
                LocalDateTime inicioReserva = LocalDateTime.of(reserva.getData(), reserva.getHora_Inicio());
                if (!inicioReserva.isAfter(HorarioLocaSport.emHorarioLocal(instante))) {
                        throw new IllegalArgumentException("Não é possível reservar um horário que já começou.");
                }

                disponibilidadeService.validarDisponibilidade(reserva);
                bloqueioQuadraService.validarBloqueio(reserva);

                reserva.setValor(calcularValorReserva(reserva));

                boolean existeConflito = reservaRepository.existeConflito(
                        reserva.getQuadra().getId(),
                        reserva.getData(),
                        reserva.getHora_Inicio(),
                        reserva.getHora_Fim());

                if (existeConflito) {
                        throw new IllegalArgumentException(
                                "A quadra já possui uma reserva nesse horário.");
                }

                ReservaStatus pendente = reservaStatusRepository
                        .findByDescricaoIgnoreCase("Pendente")
                        .orElseThrow(() -> new IllegalStateException(
                                "Status de reserva Pendente não cadastrado."));

                reserva.setUsuario(usuario);
                reserva.setStatus(pendente);

                BigDecimal percentualTaxa = obterPercentualTaxaReserva(reserva);

                reserva.registrarValores(HorarioLocaSport.emUtc(instante), percentualTaxa);

                if (percentualTaxa != null
                        && percentualTaxa.compareTo(BigDecimal.ZERO) > 0) {
                        reserva.setDataExpiracao(
                                HorarioLocaSport.emUtc(instante).plusMinutes(30));
                } else {
                        reserva.setDataExpiracao(null);
                }

                Reserva reservaSalva = reservaRepository.save(reserva);

                LogReserva log = new LogReserva();
                log.setAcao("Criacao");
                log.setData_hora(HorarioLocaSport.emUtc(instante));
                log.setUsuario(usuario);
                log.setReserva(reservaSalva);

                RegistroLog.preencher(log, RegistroLog.autor(usuario), "Reserva criada.", null,
                        RegistroLog.status(reservaSalva), "Sucesso", RegistroLog.reserva(reservaSalva));
                logReservaRepository.save(log);

                return reservaSalva;
        }

        /**
         * Obtém o percentual da taxa de reserva.
         *
         * Prioridade:
         * 1. Percentual personalizado da quadra, quando informado.
         * 2. Percentual padrão configurado na arena.
         */
        private BigDecimal obterPercentualTaxaReserva(Reserva reserva) {

                if (reserva == null
                        || reserva.getQuadra() == null
                        || reserva.getQuadra().getArena() == null) {
                        throw new IllegalArgumentException(
                                "Não foi possível identificar a arena da reserva.");
                }

                BigDecimal percentualQuadra =
                        reserva.getQuadra().getPercentualTaxaReserva();

                if (percentualQuadra != null) {
                        return percentualQuadra;
                }

                return reserva.getQuadra()
                        .getArena()
                        .getPercentualTaxaReserva();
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

                return valorPorHora.multiply(BigDecimal.valueOf(horas));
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
                        diaSemana);

                return tarifas.stream()
                        .filter(tarifa -> !reserva.getHora_Inicio().isBefore(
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
                        reserva.getHora_Fim());
        }

        // Consulta os horários disponíveis para o aplicativo do cliente.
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

                LocalDateTime agora = HorarioLocaSport.emHorarioLocal(relogio.instant());
                LocalDate hoje = agora.toLocalDate();

                if (data.isBefore(hoje)) {
                        throw new IllegalArgumentException(
                                "Não é possível consultar horários de uma data passada.");
                }

                // Consulta simples, sem FOR UPDATE, pois esta transação é readOnly.
                var quadra = quadraRepository
                        .findById(quadraId)
                        .orElseThrow(() -> new IllegalArgumentException(
                                "Quadra não encontrada."));

                if (quadra.getStatus() != null && quadra.getStatus().getTipo() == QuadraStatus.Tipo.INTERDITADA) {
                        return List.of();
                }
                if (quadra.isExcluida()) {
                        throw new IllegalArgumentException("Esta quadra foi excluída.");
                }

                if (quadra.getArena() == null
                        || quadra.getArena().getStatus() == null
                        || quadra.getArena().getStatus().getTipo()
                        != ArenaStatus.Tipo.ATIVA) {
                        throw new IllegalArgumentException(
                                "Não é possível consultar horários de uma arena inativa.");
                }

                DiaSemana diaSemana = switch (data.getDayOfWeek()) {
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

                List<LocalTime> horariosDisponiveis = new ArrayList<>();

                for (LocalTime inicio : horariosCandidatos) {

                        LocalTime fim = inicio.plusHours(duracaoHoras);

                        if (!LocalDateTime.of(data, inicio).isAfter(agora)) {
                                continue;
                        }

                        Reserva reservaTeste = new Reserva();

                        reservaTeste.setQuadra(quadra);
                        reservaTeste.setData(data);
                        reservaTeste.setHora_Inicio(inicio);
                        reservaTeste.setHora_Fim(fim);

                        boolean disponivel = true;

                        try {
                                disponibilidadeService.validarDisponibilidade(
                                        reservaTeste);
                        } catch (IllegalArgumentException e) {
                                disponivel = false;
                        }

                        if (!disponivel) {
                                continue;
                        }

                        try {
                                bloqueioQuadraService.validarBloqueio(
                                        reservaTeste);
                        } catch (IllegalArgumentException e) {
                                disponivel = false;
                        }

                        if (!disponivel) {
                                continue;
                        }

                        boolean existeConflito = reservaRepository.existeConflito(
                                quadraId,
                                data,
                                inicio,
                                fim);

                        if (!existeConflito) {
                                horariosDisponiveis.add(inicio);
                        }
                }

                return horariosDisponiveis;
        }

        @Transactional
        public void cancelarReservasExpiradas() {

                LocalDateTime agora = HorarioLocaSport.emUtc(relogio.instant());

                List<Reserva> expiradas =
                        reservaRepository.buscarReservasExpiradas(agora);

                ReservaStatus cancelada = reservaStatusRepository
                        .findByDescricaoIgnoreCase("Cancelada")
                        .orElseThrow(() -> new IllegalStateException(
                                "Status de reserva Cancelada não cadastrado."));

                for (Reserva reservaEncontrada : expiradas) {

                        Reserva reserva = reservaRepository
                                .buscarPorIdComBloqueio(reservaEncontrada.getId())
                                .orElse(null);

                        if (reserva == null
                                || reserva.getStatus() == null
                                || reserva.getStatus().getDescricao() == null) {
                                continue;
                        }

                        if (!"Pendente".equalsIgnoreCase(
                                reserva.getStatus().getDescricao())) {
                                continue;
                        }

                        if (reserva.getDataExpiracao() == null
                                || reserva.getDataExpiracao().isAfter(agora)) {
                                continue;
                        }

                        Pagamento pagamento = pagamentoRepository
                                .findFirstByReserva_Id(reserva.getId())
                                .orElse(null);

                        String anterior = RegistroLog.status(reserva);
                        reserva.setStatus(cancelada);
                        reservaRepository.save(reserva);

                        LogReserva logReserva = new LogReserva();
                        logReserva.setAcao("ExpiracaoAutomatica");
                        logReserva.setData_hora(agora);
                        logReserva.setUsuario(null);
                        logReserva.setReserva(reserva);

                        RegistroLog.preencher(logReserva, RegistroLog.sistema(RegistroLog.SISTEMA),
                                "Reserva expirada automaticamente por ausência de pagamento no prazo.",
                                anterior, RegistroLog.status(reserva), "Sucesso", RegistroLog.reserva(reserva));
                        logReservaRepository.save(logReserva);

                        if (pagamento == null || pagamento.getStatus() == null) {
                                continue;
                        }

                        String statusPagamento =
                                pagamento.getStatus().getDescricao();

                        String acaoLog = null;

                        if ("Pendente".equalsIgnoreCase(statusPagamento)) {
                                acaoLog = "ReservaExpiradaPagamentoPendente";
                        } else if ("Aprovado".equalsIgnoreCase(statusPagamento)) {
                                acaoLog = "ReservaExpiradaPagamentoAprovado";
                        }

                        if (acaoLog != null) {
                                LogPagamento logPagamento = new LogPagamento();
                                logPagamento.setAcao(acaoLog);
                                logPagamento.setData_hora(agora);
                                logPagamento.setUsuario(null);
                                logPagamento.setPagamento(pagamento);

                                RegistroLog.preencher(logPagamento, RegistroLog.sistema(RegistroLog.SISTEMA),
                                        "Reserva associada ao pagamento expirou.", RegistroLog.status(pagamento),
                                        RegistroLog.status(pagamento), "Sucesso", RegistroLog.pagamento(pagamento));
                                logPagamentoRepository.save(logPagamento);
                        }
                }
        }

        @Transactional
        public Reserva cancelarReserva(Long reservaId, Usuario usuario) {

                if (usuario == null || usuario.getId() == null) {
                        throw new IllegalArgumentException(
                                "Usuário não informado.");
                }

                Reserva reserva = reservaRepository.buscarPorIdComBloqueio(reservaId)
                        .orElseThrow(() -> new IllegalArgumentException(
                                "Reserva não encontrada."));

                if (reserva.getUsuario() == null
                        || !reserva.getUsuario().getId().equals(usuario.getId())) {
                        throw new IllegalArgumentException(
                                "Você não tem permissão para cancelar esta reserva.");
                }

                if (reserva.getStatus() == null
                        || reserva.getStatus().getDescricao() == null) {
                        throw new IllegalStateException(
                                "A reserva não possui status válido.");
                }

                String statusAtual = reserva.getStatus().getDescricao();

                if (!statusAtual.equalsIgnoreCase("Pendente")
                        && !statusAtual.equalsIgnoreCase("Confirmada")) {
                        throw new IllegalArgumentException(
                                "Esta reserva não pode ser cancelada.");
                }

                LocalDateTime inicioReserva = LocalDateTime.of(
                        reserva.getData(),
                        reserva.getHora_Inicio());

                Instant agora = relogio.instant();
                Instant instanteInicio = inicioReserva.atZone(HorarioLocaSport.FUSO_ARENAS).toInstant();
                if (!instanteInicio.isAfter(agora)) {
                        throw new IllegalArgumentException(
                                "Não é possível cancelar uma reserva cujo horário já começou.");
                }

                boolean elegivelParaEstornoFuturo =
                        !agora.isAfter(instanteInicio.minus(Duration.ofHours(24)));
                LocalDateTime agoraUtc = HorarioLocaSport.emUtc(agora);

                Pagamento pagamento = pagamentoService.encerrarCartaoAntesDeCancelarReserva(reservaId);
                if (pagamento == null) {
                        pagamento = pagamentoRepository.findFirstByReserva_Id(reservaId).orElse(null);
                }

                ReservaStatus cancelada = reservaStatusRepository
                        .findByDescricaoIgnoreCase("Cancelada")
                        .orElseThrow(() -> new IllegalStateException(
                                "Status de reserva Cancelada não cadastrado."));

                reserva.setStatus(cancelada);

                LogReserva logReserva = new LogReserva();
                logReserva.setAcao(elegivelParaEstornoFuturo
                        ? "CancelamentoComAntecedencia24h"
                        : "CancelamentoSemAntecedencia24h");
                logReserva.setData_hora(agoraUtc);
                logReserva.setUsuario(usuario);
                logReserva.setReserva(reserva);

                var detalhes = RegistroLog.reserva(reserva);
                detalhes.put("direitoEstorno", elegivelParaEstornoFuturo);
                RegistroLog.preencher(logReserva, RegistroLog.autor(usuario), "Reserva cancelada pelo cliente.",
                        statusAtual, RegistroLog.status(reserva), "Sucesso", detalhes);
                logReservaRepository.save(logReserva);

                if (pagamento != null && pagamento.getStatus() != null) {

                        String statusPagamento =
                                pagamento.getStatus().getDescricao();

                        String acaoLog = null;

                        if ("Pendente".equalsIgnoreCase(statusPagamento)) {
                                acaoLog = "ReservaCanceladaPagamentoPendente";
                        } else if ("Aprovado".equalsIgnoreCase(statusPagamento)) {
                                acaoLog = elegivelParaEstornoFuturo
                                        ? "ReservaCanceladaPagamentoAprovadoElegivelEstorno"
                                        : "ReservaCanceladaPagamentoAprovadoSemElegibilidadeEstorno";
                        }

                        if (acaoLog != null) {
                                LogPagamento logPagamento = new LogPagamento();
                                logPagamento.setAcao(acaoLog);
                                logPagamento.setData_hora(agoraUtc);
                                logPagamento.setUsuario(usuario);
                                logPagamento.setPagamento(pagamento);
                                RegistroLog.preencher(logPagamento, RegistroLog.autor(usuario),
                                        "Reserva associada ao pagamento foi cancelada.", RegistroLog.status(pagamento),
                                        RegistroLog.status(pagamento), "Sucesso", RegistroLog.pagamento(pagamento));

                                logPagamentoRepository.save(logPagamento);
                        }
                }

                return reservaRepository.save(reserva);
        }

        public long contarReservasHojePorAdministrador(
                Long administradorId) {

                return reservaRepository.contarReservasHojePorAdministrador(
                        HorarioLocaSport.emHorarioLocal(relogio.instant()).toLocalDate(),
                        administradorId);
        }

        public long contarReservasPendentesPorAdministrador(
                Long administradorId) {

                return reservaRepository.contarReservasPendentesPorAdministrador(
                        administradorId);
        }

        public List<Object[]> contarReservasPorDiaNaSemana(
                Long administradorId) {

                LocalDate hoje = HorarioLocaSport.emHorarioLocal(relogio.instant()).toLocalDate();
                LocalDate inicio = hoje.with(DayOfWeek.MONDAY);
                LocalDate fim = hoje.with(DayOfWeek.SUNDAY);

                return reservaRepository.contarReservasPorDiaNaSemana(
                        administradorId,
                        inicio,
                        fim);
        }

        public List<ReservaPainelResponse> listarNoPeriodo(
                        Long administradorId, LocalDate inicio, LocalDate fim) {
                return reservaRepository.listarNoPeriodo(administradorId, inicio, fim, null);
        }

        public List<Reserva> buscarProximasReservas(
                Long administradorId) {

                LocalDateTime agora = HorarioLocaSport.emHorarioLocal(relogio.instant());

                return reservaRepository.buscarProximasReservasPorAdministrador(
                        administradorId,
                        agora.toLocalDate(),
                        agora.toLocalTime());
        }
}
