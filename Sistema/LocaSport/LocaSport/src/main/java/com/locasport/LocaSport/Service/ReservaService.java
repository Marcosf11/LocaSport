
package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.dto.ProximaReservaResponse;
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

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import com.locasport.LocaSport.dto.ReservaPainelResponse;
import com.locasport.LocaSport.dto.ReservasPorDiaResponse;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class ReservaService {

        private final Clock relogio;

        @org.springframework.beans.factory.annotation.Autowired
        private PagamentoService conciliacaoPagamentos;

        @org.springframework.beans.factory.annotation.Autowired
        private org.springframework.transaction.support.TransactionTemplate transacao;

        private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(ReservaService.class);
        private final ReservaRepository reservaRepository;
        private final LogReservaRepository logReservaRepository;
        private final TarifaService tarifaService;
        private final DisponibilidadeService disponibilidadeService;
        private final ReservaStatusRepository reservaStatusRepository;
        private final QuadraRepository quadraRepository;
        private final PagamentoRepository pagamentoRepository;
        private final CancelamentoService cancelamentos;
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
                CancelamentoService cancelamentos) {

                this.relogio = relogio;
                this.cancelamentos = cancelamentos;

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
        public Reserva criar(Reserva reserva, Usuario usuario, BigDecimal taxaEsperada) {
                Reserva criada = salvar(reserva, usuario);
                BigDecimal taxa = criada.getPercentualTaxaRegistrado();
                if (taxa == null || taxa.signum() < 0) {
                        throw new IllegalArgumentException("Taxa de reserva inválida.");
                }
                if (taxaEsperada != null && taxa.compareTo(taxaEsperada) != 0) {
                        throw new ConflitoAgendaException("A taxa mudou. Consulte novamente o orçamento.");
                }
                // A confirmação ocorre antes de liberar a quadra ou publicar a reserva pendente.
                return taxa.signum() == 0
                        ? conciliacaoPagamentos.confirmarReservaSemTaxa(criada.getId(), usuario)
                        : criada;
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
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Quadra não encontrada."));

                reserva.setQuadra(quadraBloqueada);

                if (reserva.getQuadra().getStatus() != null && reserva.getQuadra().getStatus().getTipo()
                        == QuadraStatus.Tipo.INTERDITADA) {
                        throw new ConflitoAgendaException("Esta quadra está interditada.");
                }
                if (quadraBloqueada.getStatus() != null && quadraBloqueada.getStatus().getTipo() == QuadraStatus.Tipo.INATIVA) {
                        throw new ConflitoAgendaException("Esta quadra está inativa.");
                }
                if (reserva.getQuadra().isExcluida()) {
                        throw new ConflitoAgendaException("Esta quadra foi excluída.");
                }

                if (reserva.getQuadra().getArena() == null
                        || reserva.getQuadra().getArena().getStatus() == null
                        || reserva.getQuadra().getArena().getStatus().getTipo()
                        != ArenaStatus.Tipo.ATIVA) {
                        throw new ConflitoAgendaException(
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
                        throw new ConflitoAgendaException(
                                "A quadra já possui uma reserva nesse horário.");
                }

                ReservaStatus pendente = reservaStatusRepository
                        .findByDescricaoIgnoreCase("Pendente")
                        .orElseThrow(() -> new IllegalStateException(
                                "Status de reserva Pendente não cadastrado."));

                reserva.setId(null);
                reserva.setUsuario(usuario);
                reserva.setStatus(pendente);

                BigDecimal percentualTaxa = obterPercentualTaxaReserva(reserva);

                reserva.registrarValores(HorarioLocaSport.emUtc(instante), percentualTaxa);
                if (reserva.valorTaxaRegistrado() != null
                        && !CapacidadeMonetaria.cabeEmDecimalDeCentavos(reserva.valorTaxaRegistrado(), 38)) {
                        throw new IllegalArgumentException("O valor da taxa excede a capacidade de armazenamento da reserva.");
                }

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

                BigDecimal total = valorPorHora.multiply(BigDecimal.valueOf(horas));
                if (!CapacidadeMonetaria.cabeEmDecimalDeCentavos(total, 38)) {
                        throw new IllegalArgumentException("O total não pode ser armazenado como valor da reserva em centavos.");
                }
                return total;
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

                var correspondentes = tarifas.stream()
                        .filter(TarifaService::utilizavel)
                        .filter(tarifa -> TarifaService.cobrePeriodo(
                                tarifa, reserva.getHora_Inicio(), reserva.getHora_Fim()))
                        .limit(2)
                        .toList();
                if (correspondentes.isEmpty()) {
                        throw new ConflitoAgendaException("Nenhuma tarifa válida cobre todo o período solicitado.");
                }
                if (correspondentes.size() > 1) {
                        throw new ResponseStatusException(HttpStatus.CONFLICT,
                                "Mais de uma tarifa ativa cobre o período solicitado.");
                }
                return correspondentes.getFirst();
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
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Quadra não encontrada."));

                if (quadra.getStatus() != null && (quadra.getStatus().getTipo() == QuadraStatus.Tipo.INTERDITADA
                        || quadra.getStatus().getTipo() == QuadraStatus.Tipo.INATIVA)) {
                        return List.of();
                }
                if (quadra.isExcluida()) {
                        throw new ConflitoAgendaException("Esta quadra foi excluída.");
                }

                if (quadra.getArena() == null
                        || quadra.getArena().getStatus() == null
                        || quadra.getArena().getStatus().getTipo()
                        != ArenaStatus.Tipo.ATIVA) {
                        throw new ConflitoAgendaException(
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

                if (horariosCandidatos.isEmpty()
                        || (data.equals(hoje) && !horariosCandidatos.getLast().isAfter(agora.toLocalTime()))) {
                        return List.of();
                }
                var janelas = disponibilidadeService.intervalosDoDia(quadraId, diaSemana.name());
                if (janelas.isEmpty()) return List.of();
                var bloqueios = bloqueioQuadraService.bloqueiosDoDia(quadraId, data);
                // Uma pendência ocupa o horário até a transição de status, mesmo após o prazo.
                var ocupacoes = reservaRepository.ocupacoesDoDia(quadraId, data);
                List<LocalTime> horariosDisponiveis = new ArrayList<>();
                for (LocalTime inicio : horariosCandidatos) {
                        if (!LocalDateTime.of(data, inicio).isAfter(agora)) continue;
                        LocalTime fim = inicio.plusHours(duracaoHoras);
                        if (!fim.isAfter(inicio)) continue;
                        if (janelas.stream().noneMatch(j -> j.cobre(inicio, fim))) continue;
                        if (bloqueios.stream().anyMatch(b -> b.sobrepoe(inicio, fim))) continue;
                        if (ocupacoes.stream().noneMatch(r -> r.sobrepoe(inicio, fim))) {
                                horariosDisponiveis.add(inicio);
                        }
                }
                return horariosDisponiveis;
        }

        private final LoteExpiracao expiracoes = new LoteExpiracao();

        public void cancelarReservasExpiradas() {
                LocalDateTime agora = HorarioLocaSport.emUtc(relogio.instant());
                expiracoes.executar((ultimo, pagina) -> reservaRepository.buscarIdsReservasExpiradas(agora, ultimo, pagina),
                        id -> {
                                var consultas = conciliacaoPagamentos.consultarAntesDeExpirar(id);
                                transacao.executeWithoutResult(tx -> expirarReserva(id, agora, consultas));
                        }, log, "reserva");
        }

        private void expirarReserva(Long id, LocalDateTime agora, java.util.Map<Long, PagamentoService.ConsultaExpiracao> consultas) {
                Reserva reserva = reservaRepository
                        .buscarPorIdComBloqueio(id)
                        .orElse(null);

                if (reserva == null
                        || reserva.getStatus() == null
                        || reserva.getStatus().getDescricao() == null) {
                        return;
                }

                if (!"Pendente".equalsIgnoreCase(
                        reserva.getStatus().getDescricao())) {
                        return;
                }

                if (reserva.getDataExpiracao() == null
                        || reserva.getDataExpiracao().isAfter(agora)) {
                        return;
                }

                conciliacaoPagamentos.reconciliarAntesDeExpirarReserva(reserva, consultas);
                if (!"Pendente".equalsIgnoreCase(RegistroLog.status(reserva))) return;

                Pagamento pagamento = pagamentoRepository
                        .findFirstByReserva_Id(reserva.getId())
                        .orElse(null);

                ReservaStatus cancelada = reservaStatusRepository.findByDescricaoIgnoreCase("Cancelada")
                        .orElseThrow(() -> new IllegalStateException("Status de reserva Cancelada não cadastrado."));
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
                        return;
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

        @Transactional
        public Reserva cancelarReserva(Long reservaId, Usuario usuario) {
                return cancelamentos.cancelar(reservaId, usuario);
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

        public List<ReservasPorDiaResponse> contarReservasPorDiaNaSemana(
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
                        Long administradorId, LocalDate inicio, LocalDate fim, Long quadraId, org.springframework.data.domain.Pageable pagina) {
                return reservaRepository.listarNoPeriodo(administradorId, inicio, fim, quadraId, pagina);
        }

        public List<ProximaReservaResponse> buscarProximasReservas(Long administradorId, org.springframework.data.domain.Pageable pagina) {
                LocalDateTime agora = HorarioLocaSport.emHorarioLocal(relogio.instant());

                return reservaRepository.buscarProximasReservasPorAdministrador(
                        administradorId,
                        agora.toLocalDate(),
                        agora.toLocalTime(), pagina);
        }
}
