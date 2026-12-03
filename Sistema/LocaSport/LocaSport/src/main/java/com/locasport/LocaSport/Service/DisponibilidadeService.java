
package com.locasport.LocaSport.Service;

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

import org.springframework.stereotype.Service;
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

    @Transactional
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

        Quadra quadra = buscarQuadraDoAdministrador(
                disponibilidade.getQuadra().getId(), usuario);

        disponibilidade.setQuadra(quadra);

        Disponibilidade salva =
                disponibilidadeRepository.save(disponibilidade);

        registrarLog(salva, usuario, "Criacao", Map.of());

        return salva;
    }

    @Transactional
    public Disponibilidade atualizar(
            Long id,
            Disponibilidade dadosAtualizados,
            Usuario usuario) {

        validarAdministrador(usuario);

        if (dadosAtualizados == null) {
            throw new IllegalArgumentException(
                    "Os dados da disponibilidade são obrigatórios.");
        }

        Disponibilidade existente = disponibilidadeRepository
                .findById(id)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Disponibilidade não encontrada."));

        if (existente.getQuadra() == null
                || existente.getQuadra().getId() == null) {
            throw new IllegalStateException(
                    "A disponibilidade não possui uma quadra válida.");
        }

        // Confere se o administrador tem acesso à quadra atual.
        buscarQuadraDoAdministrador(
                existente.getQuadra().getId(), usuario);

        // Se uma nova quadra for informada, também verifica a propriedade.
        Long quadraId = existente.getQuadra().getId();

        if (dadosAtualizados.getQuadra() != null
                && dadosAtualizados.getQuadra().getId() != null) {
            quadraId = dadosAtualizados.getQuadra().getId();
        }

        Quadra quadra = buscarQuadraDoAdministrador(quadraId, usuario);

        var antes = RegistroLog.disponibilidade(existente);
        existente.setDiaSemana(dadosAtualizados.getDiaSemana());
        existente.setHoraInicio(dadosAtualizados.getHoraInicio());
        existente.setHoraFim(dadosAtualizados.getHoraFim());
        existente.setDisponivel(dadosAtualizados.isDisponivel());
        existente.setQuadra(quadra);

        Disponibilidade atualizada =
                disponibilidadeRepository.save(existente);

        registrarLog(atualizada, usuario, "Atualizacao", antes);

        return atualizada;
    }

    @Transactional
    public void excluir(Long id, Usuario usuario) {

        validarAdministrador(usuario);

        Disponibilidade disponibilidade = disponibilidadeRepository
                .findById(id)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Disponibilidade não encontrada."));

        if (disponibilidade.getQuadra() == null
                || disponibilidade.getQuadra().getId() == null) {
            throw new IllegalStateException(
                    "A disponibilidade não possui uma quadra válida.");
        }

        buscarQuadraDoAdministrador(
                disponibilidade.getQuadra().getId(), usuario);

        if (!disponibilidade.isFlAtivo()) {
            throw new IllegalArgumentException(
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
            throw new IllegalArgumentException(
                    "Quadra não disponível nesse dia e horário.");
        }
    }

    public List<Disponibilidade> listarDisponibilidades() {
        return disponibilidadeRepository
                .findByFlAtivoTrueAndDisponivelTrue();
    }

    private void validarAdministrador(Usuario usuario) {

        if (usuario == null || usuario.getId() == null) {
            throw new IllegalArgumentException(
                    "Usuário autenticado não informado.");
        }

        if (usuario.getPerfil() == null
                || !"Administrador".equalsIgnoreCase(usuario.getPerfil())) {
            throw new IllegalArgumentException(
                    "Somente administradores podem gerenciar disponibilidades.");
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

        if (quadra.getArena() == null
                || quadra.getArena().getAdministrador() == null
                || !usuario.getId().equals(
                        quadra.getArena().getAdministrador().getId())) {

            throw new IllegalArgumentException(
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
