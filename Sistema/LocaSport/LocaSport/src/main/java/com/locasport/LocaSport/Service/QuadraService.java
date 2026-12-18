
package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.config.HorarioLocaSport;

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
import java.util.Map;
import java.util.LinkedHashMap;

import com.locasport.LocaSport.repository.ReservaRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class QuadraService {

        private final QuadraRepository quadraRepository;
        private final LogQuadraRepository logQuadraRepository;
        private final ArenaRepository arenaRepository;
        private final QuadraStatusRepository quadraStatusRepository;
        private final ReservaRepository reservaRepository;

        private final CancelamentoService cancelamentos;

        public QuadraService(
                        QuadraRepository quadraRepository,
                        LogQuadraRepository logQuadraRepository,
                        ArenaRepository arenaRepository,
                        QuadraStatusRepository quadraStatusRepository,
                        ReservaRepository reservaRepository, CancelamentoService cancelamentos) {

                this.quadraRepository = quadraRepository;
                this.logQuadraRepository = logQuadraRepository;
                this.arenaRepository = arenaRepository;
                this.quadraStatusRepository = quadraStatusRepository;
                this.reservaRepository = reservaRepository;
                this.cancelamentos = cancelamentos;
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

                quadra.setId(null);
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

                        if (QuadraStatus.Tipo.EXCLUIDA == status.getTipo()) {
                                throw new IllegalArgumentException("Use a ação Excluir quadra para alterar para esse status.");
                        }
                        quadra.setStatus(status);
                }

                Quadra quadraSalva = quadraRepository.save(quadra);

                registrarLog(quadraSalva, usuario, "Criacao");

                return quadraSalva;
        }

        @Transactional
        public Quadra atualizar(
                        Long id, Quadra dados, Usuario usuario) {
                return atualizar(id, dados, usuario, null, null);
        }

        @Transactional
        public Quadra atualizar(Long id, Quadra dados, Usuario usuario, String motivo, Integer quantidade) {
                return atualizar(id, dados, usuario, motivo, quantidade, false);
        }

        @Transactional
        public Quadra atualizar(Long id, Quadra dados, Usuario usuario, String motivo, Integer quantidade,
                        boolean herdarTaxaArena) {
                if (herdarTaxaArena && dados != null && dados.getPercentualTaxaReserva() != null) {
                        throw new IllegalArgumentException("Escolha apenas uma configuração de taxa.");
                }

                validarAdministrador(usuario);

                if (dados == null) {
                        throw new IllegalArgumentException(
                                        "Os dados da quadra são obrigatórios.");
                }

                Quadra existente = quadraRepository.buscarPorIdComBloqueio(id)
                                .filter(quadra -> !quadra.isExcluida())
                                .orElseThrow(() -> new IllegalArgumentException(
                                                "Quadra não encontrada."));

                validarProprietario(existente, usuario);

                var antes = RegistroLog.quadra(existente);
                String fotoAnterior = existente.getFotoUrl();

                if (dados.getDescricao() != null) {
                        if (dados.getDescricao().isBlank()) {
                                throw new IllegalArgumentException(
                                                "A descrição da quadra não pode ficar vazia.");
                        }

                        if (dados.getDescricao().length() > 255) {
                                throw new IllegalArgumentException("Informe até 255 caracteres para a quadra.");
                        }
                        existente.setDescricao(dados.getDescricao().strip());
                }

                if (dados.getModalidade() != null) {
                        existente.setModalidade(normalizarModalidade(dados.getModalidade()));
                }

                boolean interditou = false;
                if (dados.getStatus() != null) {
                        if (dados.getStatus().getId() == null) {
                                throw new IllegalArgumentException(
                                                "Informe o status da quadra.");
                        }

                        QuadraStatus status = quadraStatusRepository
                                        .findById(dados.getStatus().getId())
                                        .orElseThrow(() -> new IllegalArgumentException(
                                                        "Status da quadra não encontrado."));

                        if (QuadraStatus.Tipo.EXCLUIDA == status.getTipo()) {
                                throw new IllegalArgumentException("Use a ação Excluir quadra para alterar para esse status.");
                        }
                        if (status.getTipo() == QuadraStatus.Tipo.INTERDITADA
                                && (existente.getStatus() == null || existente.getStatus().getTipo() != QuadraStatus.Tipo.INTERDITADA)) {
                                cancelamentos.interditar(id, usuario, motivo, quantidade);
                                interditou = true;
                        }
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

                if (herdarTaxaArena) {
                        existente.setPercentualTaxaReserva(null);
                } else if (dados.getPercentualTaxaReserva() != null) {
                        if (dados.getPercentualTaxaReserva().stripTrailingZeros().scale() > 2) {
                                throw new IllegalArgumentException("Informe a taxa com até duas casas decimais.");
                        }
                        validarPercentualTaxaReserva(
                                        dados.getPercentualTaxaReserva());

                        existente.setPercentualTaxaReserva(
                                        dados.getPercentualTaxaReserva());
                }

                Quadra atualizada = quadraRepository.save(existente);

                registrarLog(atualizada, usuario, interditou ? "Interdicao" : "Atualizacao",
                                interditou ? "INTERDICAO" : null, antes, interditou ? quantidade : null,
                                !java.util.Objects.equals(fotoAnterior, atualizada.getFotoUrl()));

                return atualizada;
        }

        @Transactional(readOnly = true)
        public int impactoInterdicao(Long id, Usuario usuario) {
                buscarPorId(id, usuario);
                return cancelamentos.futuras(id, false).size();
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

                Quadra quadra = quadraRepository.buscarPorIdComBloqueio(id)
                                .filter(item -> !item.isExcluida())
                                .orElseThrow(() -> new IllegalArgumentException(
                                                "Quadra não encontrada."));

                validarProprietario(quadra, usuario);

                if (quadra.getStatus() != null
                                && quadra.getStatus().getTipo() == QuadraStatus.Tipo.INATIVA) {
                        throw new IllegalArgumentException(
                                        "Esta quadra já está inativa.");
                }

                var antes = RegistroLog.quadra(quadra);
                quadra.setStatus(buscarStatus(QuadraStatus.Tipo.INATIVA));

                Quadra desativada = quadraRepository.save(quadra);

                registrarLog(desativada, usuario, "Desativacao", null, antes, null, false);

                return desativada;
        }

        @Transactional(readOnly = true)
        public List<Quadra> listarPorArena(
                        Long arenaId, Usuario usuario) {

                validarAdministrador(usuario);

                buscarArenaDoAdministrador(arenaId, usuario);

                return quadraRepository.listarVisiveisPorArena(arenaId);
        }

        @Transactional(readOnly = true)
        public Quadra buscarPorId(Long id, Usuario usuario) {

                validarAdministrador(usuario);

                Quadra quadra = quadraRepository.findById(id)
                                .filter(item -> !item.isExcluida())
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

                LocalDateTime agora = HorarioLocaSport.agoraLocal();

                long ativas = quadraRepository.contarQuadrasAtivas(administradorId);

                long ocupadas = quadraRepository.contarQuadrasOcupadas(
                                administradorId,
                                agora.toLocalDate(),
                                agora.toLocalTime());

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

                Quadra quadra = quadraRepository.buscarPorIdComBloqueio(id)
                                .orElseThrow(() -> new IllegalArgumentException("Quadra não encontrada."));
                validarProprietario(quadra, usuario);

                if (quadra.isExcluida()) {
                        return;
                }

                LocalDateTime agora = HorarioLocaSport.agoraLocal();
                if (reservaRepository.existeReservaEmAberto(id, agora.toLocalDate(), agora.toLocalTime())) {
                        throw new IllegalArgumentException("A quadra tem reservas em aberto e não pode ser excluída.");
                }

                var antes = RegistroLog.quadra(quadra);
                quadra.setStatus(buscarStatus(QuadraStatus.Tipo.EXCLUIDA));
                quadraRepository.save(quadra);
                registrarLog(quadra, usuario, "Exclusao", null, antes, null, false);
        }

        private void registrarLog(
                        Quadra quadra, Usuario usuario, String acao) {
                registrarLog(quadra, usuario, acao, null, Map.of(), null, false);
        }

        private void registrarLog(Quadra quadra, Usuario usuario, String acao, String motivo,
                        Map<String, Object> antes, Integer quantidade, boolean fotoAlterada) {
                LogQuadra log = new LogQuadra();

                log.setAcao(acao);
                log.setMotivo(motivo);
                log.setData_hora(HorarioLocaSport.agoraUtc());
                log.setUsuario(usuario);
                log.setQuadra(quadra);
                log.setQuadraId(quadra.getId());
                log.setDescricaoQuadra(quadra.getDescricao());

                var detalhes = RegistroLog.quadra(quadra);
                var alteracoes = RegistroLog.alteracoes(antes, detalhes);
                if (fotoAlterada) alteracoes.put("foto", "Alterada");
                if (!antes.isEmpty()) detalhes.put("alteracoes", alteracoes);
                if (quantidade != null) {
                        detalhes.put("reservasAfetadas", quantidade);
                        detalhes.put("referenciaMotivo", "reserva_cancelamento");
                }
                String descricao = switch (acao) {
                        case "Criacao" -> "Quadra criada.";
                        case "Interdicao" -> "Quadra interditada.";
                        case "Desativacao" -> "Quadra desativada.";
                        case "Exclusao" -> "Quadra excluída logicamente.";
                        default -> alteracoes.containsKey("status") && quadra.getStatus() != null
                                && quadra.getStatus().getTipo() == QuadraStatus.Tipo.ATIVA
                                ? "Quadra reativada." : "Cadastro ou configuração da quadra alterados.";
                };
                RegistroLog.preencher(log, RegistroLog.autor(usuario), descricao, RegistroLog.estado(antes),
                        RegistroLog.estado(detalhes), "Sucesso", detalhes);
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
