
package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.dto.IntervaloAgenda;
import com.locasport.LocaSport.config.HorarioLocaSport;

import com.locasport.LocaSport.model.Disponibilidade;
import com.locasport.LocaSport.model.LogDisponibilidade;
import com.locasport.LocaSport.model.Quadra;
import com.locasport.LocaSport.model.Reserva;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.DisponibilidadeRepository;
import com.locasport.LocaSport.repository.LogDisponibilidadeRepository;
import com.locasport.LocaSport.repository.QuadraRepository;

import java.util.Map;
import java.time.DayOfWeek;
import java.util.List;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DisponibilidadeService {

    private final DisponibilidadeRepository disponibilidadeRepository;
    private final LogDisponibilidadeRepository logDisponibilidadeRepository;
    private final QuadraRepository quadraRepository;

    public DisponibilidadeService(
            DisponibilidadeRepository disponibilidadeRepository,
            LogDisponibilidadeRepository logDisponibilidadeRepository,
            QuadraRepository quadraRepository) {

        this.disponibilidadeRepository = disponibilidadeRepository;
        this.logDisponibilidadeRepository = logDisponibilidadeRepository;
        this.quadraRepository = quadraRepository;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Disponibilidade salvar(
            Disponibilidade disponibilidade,
            Usuario usuario) {

        validarAdministrador(usuario);

        if (disponibilidade == null
                || disponibilidade.getQuadra() == null
                || disponibilidade.getQuadra().getId() == null) {
            throw new IllegalArgumentException(
                    "Informe a quadra da disponibilidade.");
        }

        Quadra quadra = bloquearQuadraDoAdministrador(
                disponibilidade.getQuadra().getId(), usuario);

        disponibilidade.setId(null);
        disponibilidade.setQuadra(quadra);

        Disponibilidade salva =
                disponibilidadeRepository.save(disponibilidade);

        registrarLog(salva, usuario, "Criacao", Map.of());

        return salva;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Disponibilidade atualizar(
            Long id,
            Disponibilidade dadosAtualizados,
            Usuario usuario) {

        validarAdministrador(usuario);

        if (dadosAtualizados == null) {
            throw new IllegalArgumentException(
                    "Os dados da disponibilidade são obrigatórios.");
        }

        Long origemId = buscarQuadraId(id);
        Long destinoId = dadosAtualizados.getQuadra() == null || dadosAtualizados.getQuadra().getId() == null
                ? origemId : dadosAtualizados.getQuadra().getId();

        Quadra primeira = bloquearQuadraDoAdministrador(Math.min(origemId, destinoId), usuario);
        Quadra destino = primeira;
        if (!origemId.equals(destinoId)) {
            Quadra segunda = bloquearQuadraDoAdministrador(Math.max(origemId, destinoId), usuario);
            destino = destinoId.equals(primeira.getId()) ? primeira : segunda;
        }

        Disponibilidade existente = relerNaQuadra(id, origemId);

        var antes = RegistroLog.disponibilidade(existente);
        existente.setDiaSemana(dadosAtualizados.getDiaSemana());
        existente.setHoraInicio(dadosAtualizados.getHoraInicio());
        existente.setHoraFim(dadosAtualizados.getHoraFim());
        existente.setDisponivel(dadosAtualizados.isDisponivel());
        existente.setQuadra(destino);

        Disponibilidade atualizada =
                disponibilidadeRepository.save(existente);

        registrarLog(atualizada, usuario, "Atualizacao", antes);

        return atualizada;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void excluir(Long id, Usuario usuario) {

        validarAdministrador(usuario);

        Long quadraId = buscarQuadraId(id);
        bloquearQuadraDoAdministrador(quadraId, usuario);
        Disponibilidade disponibilidade = relerNaQuadra(id, quadraId);

        if (!disponibilidade.isFlAtivo()) {
            throw new ConflitoAgendaException(
                    "Disponibilidade já está inativa.");
        }

        var antes = RegistroLog.disponibilidade(disponibilidade);
        disponibilidade.setFlAtivo(false);
        disponibilidadeRepository.save(disponibilidade);

        registrarLog(disponibilidade, usuario, "Exclusao", antes);
    }

    public void validarDisponibilidade(Reserva reserva) {

        if (reserva == null
                || reserva.getQuadra() == null
                || reserva.getQuadra().getId() == null
                || reserva.getData() == null
                || reserva.getHora_Inicio() == null
                || reserva.getHora_Fim() == null
                || !reserva.getHora_Fim()
                        .isAfter(reserva.getHora_Inicio())) {

            throw new IllegalArgumentException(
                    "Informe a quadra, a data e um período válido.");
        }

        DayOfWeek dia = reserva.getData().getDayOfWeek();

        String diaSemana = switch (dia) {
            case MONDAY -> "SEGUNDA_FEIRA";
            case TUESDAY -> "TERCA_FEIRA";
            case WEDNESDAY -> "QUARTA_FEIRA";
            case THURSDAY -> "QUINTA_FEIRA";
            case FRIDAY -> "SEXTA_FEIRA";
            case SATURDAY -> "SABADO";
            case SUNDAY -> "DOMINGO";
        };

        List<Disponibilidade> intervalos =
                disponibilidadeRepository.buscarIntervalosDisponiveis(
                        reserva.getQuadra().getId(), diaSemana);

        boolean disponivel = intervalos.stream().anyMatch(d ->
                !reserva.getHora_Inicio().isBefore(d.getHoraInicio())
                && !reserva.getHora_Fim().isAfter(d.getHoraFim()));

        if (!disponivel) {
            throw new ConflitoAgendaException(
                    "Quadra não disponível nesse dia e horário.");
        }
    }

    @Transactional(readOnly = true)
    public List<Disponibilidade> listarDisponibilidades(Usuario usuario) {
        if (usuario == null || usuario.getId() == null || !"Administrador".equalsIgnoreCase(usuario.getPerfil())) {
            throw new AccessDeniedException("Somente administradores podem consultar a lista de disponibilidades.");
        }
        return disponibilidadeRepository.listarDisponiveisPorAdministrador(usuario.getId());
    }

    public List<IntervaloAgenda> intervalosDoDia(Long quadraId, String diaSemana) {
        return disponibilidadeRepository.buscarIntervalosDisponiveis(quadraId, diaSemana).stream()
                .map(d -> new IntervaloAgenda(d.getHoraInicio(), d.getHoraFim())).toList();
    }

    private void validarAdministrador(Usuario usuario) {

        if (usuario == null || usuario.getId() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }

        if (usuario.getPerfil() == null
                || !"Administrador".equalsIgnoreCase(usuario.getPerfil())) {
            throw new AccessDeniedException(
                    "Somente administradores podem gerenciar disponibilidades.");
        }
    }

    private Long buscarQuadraId(Long id) {
        return disponibilidadeRepository.buscarQuadraId(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Disponibilidade não encontrada."));
    }

    private Disponibilidade relerNaQuadra(Long id, Long quadraId) {
        Disponibilidade disponibilidade = disponibilidadeRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Disponibilidade não encontrada."));
        if (disponibilidade.getQuadra() == null || !quadraId.equals(disponibilidade.getQuadra().getId())) {
            throw new ConflitoAgendaException("A quadra da disponibilidade mudou. Atualize os dados e tente novamente.");
        }
        return disponibilidade;
    }

    private Quadra bloquearQuadraDoAdministrador(
            Long quadraId,
            Usuario usuario) {

        if (quadraId == null) {
            throw new IllegalArgumentException(
                    "A quadra deve ser informada.");
        }

        Quadra quadra = quadraRepository.buscarPorIdComBloqueio(quadraId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Quadra não encontrada."));

        if (quadra.getArena() == null
                || quadra.getArena().getAdministrador() == null
                || !usuario.getId().equals(
                        quadra.getArena().getAdministrador().getId())) {

            throw new AccessDeniedException(
                    "Você não tem permissão para gerenciar "
                    + "disponibilidades desta quadra.");
        }

        return quadra;
    }

    private void registrarLog(
            Disponibilidade disponibilidade,
            Usuario usuario,
            String acao, Map<String, Object> antes) {

        LogDisponibilidade log = new LogDisponibilidade();
        log.setAcao(acao);
        log.setData_hora(HorarioLocaSport.agoraUtc());
        log.setUsuario(usuario);
        log.setDisponibilidade(disponibilidade);

        var detalhes = RegistroLog.disponibilidade(disponibilidade);
        String descricao = switch (acao) {
            case "Criacao" -> "Horário de funcionamento criado.";
            case "Exclusao" -> "Horário de funcionamento desativado.";
            default -> "Horário de funcionamento alterado.";
        };
        if (!antes.isEmpty()) detalhes.put("alteracoes", RegistroLog.alteracoes(antes, detalhes));
        RegistroLog.preencher(log, RegistroLog.autor(usuario), descricao, RegistroLog.estado(antes),
                RegistroLog.estado(detalhes), "Sucesso", detalhes);
        logDisponibilidadeRepository.save(log);
    }
}
