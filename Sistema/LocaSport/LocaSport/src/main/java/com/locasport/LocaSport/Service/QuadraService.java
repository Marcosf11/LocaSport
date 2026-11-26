
package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.model.Arena;
import com.locasport.LocaSport.model.LogQuadra;
import com.locasport.LocaSport.model.Quadra;
import com.locasport.LocaSport.model.QuadraStatus;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.ArenaRepository;
import com.locasport.LocaSport.repository.LogQuadraRepository;
import com.locasport.LocaSport.repository.QuadraRepository;
import com.locasport.LocaSport.repository.QuadraStatusRepository;
import com.locasport.LocaSport.dto.QuadraClienteResponse;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Map;
import java.util.LinkedHashMap;

import com.locasport.LocaSport.repository.ReservaRepository;
import com.locasport.LocaSport.repository.DisponibilidadeRepository;
import com.locasport.LocaSport.repository.TarifaRepository;
import com.locasport.LocaSport.repository.BloqueioQuadraRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.locasport.LocaSport.repository.AvaliacaoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
public class QuadraService {

        private final QuadraRepository quadraRepository;
        private final LogQuadraRepository logQuadraRepository;
        private final ArenaRepository arenaRepository;
        private final QuadraStatusRepository quadraStatusRepository;
        private final ReservaRepository reservaRepository;
        private final DisponibilidadeRepository disponibilidadeRepository;
        private final TarifaRepository tarifaRepository;
        private final BloqueioQuadraRepository bloqueioQuadraRepository;
        private final AvaliacaoRepository avaliacaoRepository;
        private static final Logger LOGGER = LoggerFactory.getLogger(QuadraService.class);

        public QuadraService(
                        QuadraRepository quadraRepository,
                        LogQuadraRepository logQuadraRepository,
                        ArenaRepository arenaRepository,
                        QuadraStatusRepository quadraStatusRepository,
                        ReservaRepository reservaRepository,
                        DisponibilidadeRepository disponibilidadeRepository,
                        TarifaRepository tarifaRepository,
                        BloqueioQuadraRepository bloqueioQuadraRepository,
                        AvaliacaoRepository avaliacaoRepository) {

                this.quadraRepository = quadraRepository;
                this.logQuadraRepository = logQuadraRepository;
                this.arenaRepository = arenaRepository;
                this.quadraStatusRepository = quadraStatusRepository;
                this.reservaRepository = reservaRepository;
                this.disponibilidadeRepository = disponibilidadeRepository;
                this.tarifaRepository = tarifaRepository;
                this.bloqueioQuadraRepository = bloqueioQuadraRepository;
                this.avaliacaoRepository = avaliacaoRepository;
        }

        @Transactional
        public Quadra salvar(Quadra quadra, Usuario usuario) {

                validarAdministrador(usuario);

                if (quadra == null
                                || quadra.getDescricao() == null
                                || quadra.getDescricao().isBlank()) {
                        throw new IllegalArgumentException(
                                        "A descrição da quadra é obrigatória.");
                }

                validarPercentualTaxaReserva(
                                quadra.getPercentualTaxaReserva());

                if (quadra.getArena() == null
                                || quadra.getArena().getId() == null) {
                        throw new IllegalArgumentException(
                                        "Informe a arena da quadra.");
                }

                Arena arena = buscarArenaDoAdministrador(
                                quadra.getArena().getId(), usuario);

                quadra.setArena(arena);
                quadra.setModalidade(normalizarModalidade(quadra.getModalidade()));

                if (quadra.getStatus() == null
                                || quadra.getStatus().getId() == null) {
                        quadra.setStatus(buscarStatus(QuadraStatus.Tipo.ATIVA));
                } else {
                        QuadraStatus status = quadraStatusRepository
                                        .findById(quadra.getStatus().getId())
                                        .orElseThrow(() -> new IllegalArgumentException(
                                                        "Status da quadra não encontrado."));

                        status.getTipo();
                        quadra.setStatus(status);
                }

                Quadra quadraSalva = quadraRepository.save(quadra);

                registrarLog(quadraSalva, usuario, "Criacao");

                return quadraSalva;
        }

        @Transactional
        public Quadra atualizar(
                        Long id, Quadra dados, Usuario usuario) {

                validarAdministrador(usuario);

                if (dados == null) {
                        throw new IllegalArgumentException(
                                        "Os dados da quadra são obrigatórios.");
                }

                Quadra existente = quadraRepository.findById(id)
                                .orElseThrow(() -> new IllegalArgumentException(
                                                "Quadra não encontrada."));

                validarProprietario(existente, usuario);

                if (dados.getDescricao() != null) {
                        if (dados.getDescricao().isBlank()) {
                                throw new IllegalArgumentException(
                                                "A descrição da quadra não pode ficar vazia.");
                        }

                        existente.setDescricao(dados.getDescricao());
                }

                if (dados.getModalidade() != null) {
                        existente.setModalidade(normalizarModalidade(dados.getModalidade()));
                }

                if (dados.getStatus() != null) {
                        if (dados.getStatus().getId() == null) {
                                throw new IllegalArgumentException(
                                                "Informe o status da quadra.");
                        }

                        QuadraStatus status = quadraStatusRepository
                                        .findById(dados.getStatus().getId())
                                        .orElseThrow(() -> new IllegalArgumentException(
                                                        "Status da quadra não encontrado."));

                        status.getTipo();
                        existente.setStatus(status);
                }

                if (dados.getArena() != null
                                && dados.getArena().getId() != null) {

                        Arena arena = buscarArenaDoAdministrador(
                                        dados.getArena().getId(), usuario);

                        existente.setArena(arena);
                }

                if (dados.getFotoUrl() != null) {
                        existente.setFotoUrl(dados.getFotoUrl());
                }

                if (dados.getPercentualTaxaReserva() != null) {
                        validarPercentualTaxaReserva(
                                        dados.getPercentualTaxaReserva());

                        existente.setPercentualTaxaReserva(
                                        dados.getPercentualTaxaReserva());
                }

                Quadra atualizada = quadraRepository.save(existente);

                registrarLog(atualizada, usuario, "Atualizacao");

                return atualizada;
        }

        private void validarPercentualTaxaReserva(BigDecimal percentual) {

                if (percentual == null) {
                        return;
                }

                if (percentual.compareTo(BigDecimal.ZERO) < 0
                                || percentual.compareTo(new BigDecimal("100")) > 0) {
                        throw new IllegalArgumentException(
                                        "A taxa de reserva deve estar entre 0% e 100%.");
                }
        }

        @Transactional
        public Quadra desativar(Long id, Usuario usuario) {

                validarAdministrador(usuario);

                Quadra quadra = quadraRepository.findById(id)
                                .orElseThrow(() -> new IllegalArgumentException(
                                                "Quadra não encontrada."));

                validarProprietario(quadra, usuario);

                if (quadra.getStatus() != null
                                && quadra.getStatus().getTipo() == QuadraStatus.Tipo.INATIVA) {
                        throw new IllegalArgumentException(
                                        "Esta quadra já está inativa.");
                }

                quadra.setStatus(buscarStatus(QuadraStatus.Tipo.INATIVA));

                Quadra desativada = quadraRepository.save(quadra);

                registrarLog(desativada, usuario, "Desativacao");

                return desativada;
        }

        @Transactional(readOnly = true)
        public List<Quadra> listarPorArena(
                        Long arenaId, Usuario usuario) {

                validarAdministrador(usuario);

                buscarArenaDoAdministrador(arenaId, usuario);

                return quadraRepository.findByArenaId(arenaId);
        }

        @Transactional(readOnly = true)
        public Quadra buscarPorId(Long id, Usuario usuario) {

                validarAdministrador(usuario);

                Quadra quadra = quadraRepository.findById(id)
                                .orElseThrow(() -> new IllegalArgumentException(
                                                "Quadra não encontrada."));

                validarProprietario(quadra, usuario);

                return quadra;
        }

        private void validarAdministrador(Usuario usuario) {

                if (usuario == null || usuario.getId() == null) {
                        throw new IllegalArgumentException(
                                        "Usuário autenticado não informado.");
                }

                if (usuario.getPerfil() == null
                                || !"Administrador".equalsIgnoreCase(usuario.getPerfil())) {
                        throw new IllegalArgumentException(
                                        "Somente administradores podem gerenciar quadras.");
                }
        }

        private Arena buscarArenaDoAdministrador(
                        Long arenaId, Usuario usuario) {

                Arena arena = arenaRepository.findById(arenaId)
                                .orElseThrow(() -> new IllegalArgumentException(
                                                "Arena não encontrada."));

                if (arena.getAdministrador() == null
                                || !usuario.getId().equals(
                                                arena.getAdministrador().getId())) {
                        throw new IllegalArgumentException(
                                        "Você não tem permissão para gerenciar "
                                                        + "quadras desta arena.");
                }

                return arena;
        }

        private void validarProprietario(
                        Quadra quadra, Usuario usuario) {

                if (quadra.getArena() == null
                                || quadra.getArena().getId() == null) {
                        throw new IllegalStateException(
                                        "A quadra não está vinculada a uma arena.");
                }

                buscarArenaDoAdministrador(
                                quadra.getArena().getId(), usuario);
        }

        private QuadraStatus buscarStatus(QuadraStatus.Tipo tipo) {

                return quadraStatusRepository.findAll().stream()
                                .filter(status -> {
                                        try {
                                                return status.getTipo() == tipo;
                                        } catch (IllegalArgumentException e) {
                                                return false;
                                        }
                                })
                                .findFirst()
                                .orElseThrow(() -> new IllegalStateException(
                                                "O status '" + tipo.getDescricao()
                                                                + "' não está cadastrado."));
        }

        @Transactional(readOnly = true)
        public Map<String, Long> obterSituacaoQuadras(Long administradorId) {

                LocalDate hoje = LocalDate.now();
                LocalTime horaAtual = LocalTime.now();

                long ativas = quadraRepository.contarQuadrasAtivas(administradorId);

                long ocupadas = quadraRepository.contarQuadrasOcupadas(
                                administradorId,
                                hoje,
                                horaAtual);

                long bloqueadas = quadraRepository.contarQuadrasBloqueadas(administradorId);

                long disponiveis = Math.max(0, ativas - ocupadas);

                Map<String, Long> situacao = new LinkedHashMap<>();

                situacao.put("disponiveis", disponiveis);
                situacao.put("ocupadas", ocupadas);
                situacao.put("bloqueadas", bloqueadas);

                return situacao;
        }

        @Transactional
        public void excluir(Long id, Usuario usuario) {

                validarAdministrador(usuario);

                Quadra quadra = quadraRepository.findById(id)
                                .orElseThrow(() -> new IllegalArgumentException(
                                                "Quadra não encontrada."));

                validarProprietario(quadra, usuario);

                Long quadraId = quadra.getId();
                String descricaoQuadra = quadra.getDescricao();

                // Preservar reservas e seu histórico
                if (reservaRepository.existsByQuadraId(quadraId)) {
                        throw new IllegalArgumentException(
                                        "Não é possível excluir esta quadra porque existem "
                                                        + "reservas vinculadas. A quadra não será removida.");
                }

                // Preservar os registros antigos de auditoria
                List<LogQuadra> logs = logQuadraRepository.findByQuadra_Id(quadraId);

                for (LogQuadra log : logs) {
                        log.setQuadraId(quadraId);
                        log.setDescricaoQuadra(descricaoQuadra);
                        log.setQuadra(null);
                }

                logQuadraRepository.saveAll(logs);
                logQuadraRepository.flush();

                // Registrar a exclusão
                LogQuadra logExclusao = new LogQuadra();
                logExclusao.setAcao("Exclusao");
                logExclusao.setData_hora(LocalDateTime.now());
                logExclusao.setUsuario(usuario);
                logExclusao.setQuadra(null);
                logExclusao.setQuadraId(quadraId);
                logExclusao.setDescricaoQuadra(descricaoQuadra);

                logQuadraRepository.save(logExclusao);
                logQuadraRepository.flush();

                // Excluir configurações vinculadas
                disponibilidadeRepository.excluirPorQuadraId(quadraId);
                tarifaRepository.deleteByQuadraId(quadraId);
                bloqueioQuadraRepository.deleteByQuadraId(quadraId);

                // Excluir definitivamente
                quadraRepository.delete(quadra);
                quadraRepository.flush();
        }

        private void registrarLog(
                        Quadra quadra, Usuario usuario, String acao) {

                LogQuadra log = new LogQuadra();

                log.setAcao(acao);
                log.setData_hora(LocalDateTime.now());
                log.setUsuario(usuario);
                log.setQuadra(quadra);
                log.setQuadraId(quadra.getId());
                log.setDescricaoQuadra(quadra.getDescricao());

                logQuadraRepository.save(log);
        }


        private String normalizarModalidade(String valor) {
                if (valor == null || valor.isBlank()) {
                        return null;
                }
                String modalidade = valor.strip();
                if (modalidade.length() > 80) {
                        throw new IllegalArgumentException("A modalidade deve ter até 80 caracteres.");
                }
                return modalidade;
        }

        @Transactional(readOnly = true)
        public List<QuadraClienteResponse> listarDisponiveisParaCliente(
                Usuario usuario) {

                if (usuario == null || usuario.getId() == null
                        || usuario.getPerfil() == null
                        || !"Cliente".equalsIgnoreCase(usuario.getPerfil())) {

                        throw new IllegalArgumentException(
                                "Somente clientes podem consultar quadras disponíveis.");
                }

                return quadraRepository.listarQuadrasDisponiveis();
        }

}
