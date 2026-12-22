
package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.dto.IntervaloAgenda;
import com.locasport.LocaSport.config.HorarioLocaSport;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.locasport.LocaSport.model.BloqueioQuadra;
import com.locasport.LocaSport.model.LogQuadra;
import com.locasport.LocaSport.repository.LogQuadraRepository;
import com.locasport.LocaSport.model.Quadra;
import com.locasport.LocaSport.model.Reserva;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.BloqueioQuadraRepository;
import com.locasport.LocaSport.repository.QuadraRepository;
import com.locasport.LocaSport.repository.ReservaRepository;

@Service
public class BloqueioQuadraService {

    public static final class BloqueioInvalido extends IllegalArgumentException {
        private BloqueioInvalido(String mensagem) {
            super(mensagem);
        }
    }

    public record Afetada(Long id, LocalTime inicio, LocalTime fim, String status) {
        static Afetada de(Reserva r) {
            return new Afetada(r.getId(), r.getHora_Inicio(), r.getHora_Fim(), r.getStatus().getDescricao());
        }
    }

    public static final class ConfirmacaoNecessaria extends IllegalArgumentException {
        public final List<Afetada> reservas;

        private ConfirmacaoNecessaria(List<Afetada> reservas) {
            super("Confira as reservas afetadas antes de bloquear.");
            this.reservas = reservas;
        }
    }

    private final CancelamentoService cancelamentos;
    private final BloqueioQuadraRepository bloqueioRepository;
    private final QuadraRepository quadraRepository;
    private final ReservaRepository reservaRepository;
    private final LogQuadraRepository logs;

    public BloqueioQuadraService(
            BloqueioQuadraRepository bloqueioRepository,
            QuadraRepository quadraRepository,
            ReservaRepository reservaRepository,
            LogQuadraRepository logs, CancelamentoService cancelamentos) {
        this.cancelamentos = cancelamentos;
        this.logs = logs;

        this.bloqueioRepository = bloqueioRepository;
        this.quadraRepository = quadraRepository;
        this.reservaRepository = reservaRepository;
    }

    public record Resultado(@com.fasterxml.jackson.annotation.JsonUnwrapped BloqueioQuadra bloqueio,
                            int canceladas, CancelamentoService.Pendencias pendencias) {}

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Resultado salvar(
            BloqueioQuadra bloqueio, Usuario usuario, List<Afetada> confirmadas) {

        validarAdministrador(usuario);

        if (bloqueio == null
                || bloqueio.getQuadra() == null
                || bloqueio.getQuadra().getId() == null) {
            throw new BloqueioInvalido(
                    "Informe a quadra do bloqueio.");
        }

        if (bloqueio.getData() == null
                || bloqueio.getHoraInicio() == null
                || bloqueio.getHoraFim() == null) {
            throw new BloqueioInvalido(
                    "Informe a data e os horários do bloqueio.");
        }

        if (!bloqueio.getHoraFim().isAfter(bloqueio.getHoraInicio())) {
            throw new BloqueioInvalido(
                    "O horário final deve ser posterior ao inicial.");
        }

        if (bloqueio.getData().isBefore(HorarioLocaSport.hoje())) {
            throw new BloqueioInvalido(
                    "Não é possível cadastrar bloqueios em datas passadas.");
        }

        if (bloqueio.getMotivo() == null
                || bloqueio.getMotivo().isBlank()) {
            throw new BloqueioInvalido(
                    "Informe o motivo do bloqueio.");
        }

        if (bloqueio.getMotivo().length() > 255) {
            throw new BloqueioInvalido("O motivo deve ter no máximo 255 caracteres.");
        }

        Quadra quadra = bloquearQuadraDoAdministrador(bloqueio.getQuadra().getId(), usuario);

        bloqueio.setId(null);
        bloqueio.setQuadra(quadra);

        Long quadraId = quadra.getId();

        boolean existeBloqueio = bloqueioRepository.existeConflito(
                quadraId,
                bloqueio.getData(),
                bloqueio.getHoraInicio(),
                bloqueio.getHoraFim());

        if (existeBloqueio) {
            throw new BloqueioInvalido(
                    "Já existe um bloqueio nesse período.");
        }

        var afetadas = reservaRepository.afetadasComBloqueio(quadraId, bloqueio.getData(),
                bloqueio.getHoraInicio(), bloqueio.getHoraFim());
        var atual = afetadas.stream().map(Afetada::de).toList();
        if (!atual.equals(confirmadas == null ? List.of() : confirmadas)) {
            throw new ConfirmacaoNecessaria(atual);
        }
        var pendencias = afetadas.isEmpty() ? new CancelamentoService.Pendencias(0, 0, 0)
                : cancelamentos.cancelarPorInterdicao(afetadas, usuario, bloqueio.getMotivo().strip());

        bloqueio.setFlAtivo(true);

        BloqueioQuadra salvo = bloqueioRepository.save(bloqueio);
        registrarLog(salvo, usuario, true, afetadas.size());
        return new Resultado(salvo, afetadas.size(), pendencias);
    }

    public List<BloqueioQuadra> listarPorQuadra(
            Long quadraId,
            Usuario usuario) {

        validarAdministrador(usuario);

        buscarQuadraDoAdministrador(quadraId, usuario);

        return bloqueioRepository
                .findByQuadraIdAndFlAtivoTrueOrderByDataAscHoraInicioAsc(
                        quadraId);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void excluir(Long id, Usuario usuario) {

        validarAdministrador(usuario);

        Long quadraId = bloqueioRepository.buscarQuadraId(id)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Bloqueio não encontrado."));
        bloquearQuadraDoAdministrador(quadraId, usuario);
        BloqueioQuadra bloqueio = bloqueioRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Bloqueio não encontrado."));

        if (!bloqueio.isFlAtivo()) {
            throw new IllegalArgumentException(
                    "Esse bloqueio já está inativo.");
        }

        bloqueio.setFlAtivo(false);
        bloqueioRepository.save(bloqueio);
        registrarLog(bloqueio, usuario, false, 0);
    }

    private void registrarLog(BloqueioQuadra bloqueio, Usuario usuario, boolean criou, int canceladas) {
        Quadra quadra = bloqueio.getQuadra();
        var log = new LogQuadra();
        log.setQuadra(quadra);
        log.setQuadraId(quadra.getId());
        log.setDescricaoQuadra(quadra.getDescricao());
        log.setUsuario(usuario);
        log.setAcao(criou ? "BloqueioHorario" : "DesbloqueioHorario");
        log.setData_hora(HorarioLocaSport.agoraUtc());
        var detalhes = RegistroLog.quadra(quadra);
        if (criou) detalhes.put("reservasCanceladas", canceladas);
        detalhes.putAll(RegistroLog.dados("bloqueioId", bloqueio.getId(), "data", bloqueio.getData(),
                "inicio", bloqueio.getHoraInicio(), "fim", bloqueio.getHoraFim(),
                "motivo", criou ? "BLOQUEIO_HORARIO" : "REMOCAO_BLOQUEIO",
                "referenciaMotivo", "bloqueio_quadra"));
        RegistroLog.preencher(log, RegistroLog.autor(usuario),
                criou ? "Horário da quadra bloqueado." : "Bloqueio de horário desativado.",
                criou ? null : "Ativo", RegistroLog.ativo(criou), "Sucesso", detalhes);
        logs.save(log);
    }

    public void validarBloqueio(Reserva reserva) {

        boolean existeBloqueio = bloqueioRepository.existeConflito(
                reserva.getQuadra().getId(),
                reserva.getData(),
                reserva.getHora_Inicio(),
                reserva.getHora_Fim()
        );

        if (existeBloqueio) {
            throw new ConflitoAgendaException(
                    "A quadra está bloqueada nesse dia e horário.");
        }
    }

    List<IntervaloAgenda> bloqueiosDoDia(Long quadraId, LocalDate data) {
        return bloqueioRepository.bloqueiosDoDia(quadraId, data);
    }

    private void validarAdministrador(Usuario usuario) {

        if (usuario == null || usuario.getId() == null) {
            throw new IllegalArgumentException(
                    "Usuário autenticado não informado.");
        }

        if (usuario.getPerfil() == null
                || !Autorizacao.painel(usuario)) {
            throw new IllegalArgumentException(
                    "Somente administradores podem gerenciar bloqueios.");
        }
    }

    private Quadra buscarQuadraDoAdministrador(
            Long quadraId,
            Usuario usuario) {

        if (quadraId == null) {
            throw new IllegalArgumentException(
                    "A quadra deve ser informada.");
        }

        Quadra quadra = quadraRepository.findById(quadraId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Quadra não encontrada."));

        return validarProprietario(quadra, usuario);
    }

    private Quadra bloquearQuadraDoAdministrador(Long quadraId, Usuario usuario) {
        Quadra quadra = quadraRepository.buscarPorIdComBloqueio(quadraId)
                .orElseThrow(() -> new IllegalArgumentException("Quadra não encontrada."));
        return validarProprietario(quadra, usuario);
    }

    private Quadra validarProprietario(Quadra quadra, Usuario usuario) {
        if (!Autorizacao.gerencia(usuario, quadra.getArena())) {

            throw new IllegalArgumentException(
                    "Você não tem permissão para gerenciar "
                    + "bloqueios desta quadra.");
        }

        return quadra;
    }
}
