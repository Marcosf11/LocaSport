
package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.config.HorarioLocaSport;

import com.locasport.LocaSport.model.Arena;
import com.locasport.LocaSport.model.ArenaStatus;
import com.locasport.LocaSport.model.LogArena;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.ArenaRepository;
import com.locasport.LocaSport.repository.ArenaStatusRepository;
import com.locasport.LocaSport.repository.LogArenaRepository;

import java.math.BigDecimal;
import com.locasport.LocaSport.dto.EdicaoArena;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ArenaService {

    private final LogArenaRepository logArenaRepository;
    private final ArenaRepository arenaRepository;
    private final ArenaStatusRepository arenaStatusRepository;

    public ArenaService(
            LogArenaRepository logArenaRepository,
            ArenaRepository arenaRepository,
            ArenaStatusRepository arenaStatusRepository) {

        this.logArenaRepository = logArenaRepository;
        this.arenaRepository = arenaRepository;
        this.arenaStatusRepository = arenaStatusRepository;
    }

    @Transactional
    public Arena salvar(Arena arena, Usuario usuario) {

        return salvar(arena, usuario, usuario);
    }

    @Transactional
    public Arena salvar(Arena arena, Usuario usuario, Usuario responsavel) {
        if (!Autorizacao.painel(usuario) || responsavel == null || responsavel.getId() == null
                || !"Administrador".equalsIgnoreCase(responsavel.getPerfil())
                || (!Autorizacao.global(usuario) && !usuario.getId().equals(responsavel.getId()))) {
            throw new IllegalArgumentException("Administrador obrigatório.");
        }
        if (arena.getPercentualTaxaReserva() == null || arena.getPercentualTaxaReserva().signum() < 0
                || arena.getPercentualTaxaReserva().compareTo(BigDecimal.valueOf(100)) > 0
                || arena.getPercentualTaxaReserva().stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("Taxa de reserva inválida.");
        }
        arena.setId(null);
        validarCoordenadas(arena);

        if (arena.getStatus() == null
                || arena.getStatus().getId() == null) {
            throw new IllegalArgumentException(
                    "Selecione o status da arena.");
        }

        ArenaStatus status = arenaStatusRepository
                .findById(arena.getStatus().getId())
                .orElseThrow(() -> new IllegalArgumentException(
                        "O status selecionado não existe."));

        status.getTipo();

        arena.setStatus(status);
        arena.setAdministrador(responsavel);

        Arena arenaSalva = arenaRepository.save(arena);

        LogArena log = new LogArena();
        log.setAcao("Criacao");
        log.setData_hora(HorarioLocaSport.agoraUtc());
        log.setUsuario(usuario);
        log.setArena(arenaSalva);

        var detalhes = RegistroLog.arena(arenaSalva);
        detalhes.put("administradorId", responsavel.getId());
        detalhes.put("percentualTaxa", arenaSalva.getPercentualTaxaReserva());
        RegistroLog.preencher(log, RegistroLog.autor(usuario), "Arena criada.", null,
                status.getDescricao(), "Sucesso", detalhes);
        logArenaRepository.save(log);

        return arenaSalva;
    }

    @Transactional
    public Arena atualizar(Long id, EdicaoArena dados, Usuario usuario) {
        Arena arena = arenaRepository.bloquear(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!Autorizacao.gerencia(usuario, arena)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        arena.setNome(dados.nome().strip());
        arena.setEndereco(dados.endereco().strip());
        arena.setTelefone(dados.telefone() == null ? null : dados.telefone().strip());
        arena.setDescricao(dados.descricao());
        arena.setLatitude(dados.latitude().setScale(7, java.math.RoundingMode.HALF_UP));
        arena.setLongitude(dados.longitude().setScale(7, java.math.RoundingMode.HALF_UP));
        arena.setPercentualTaxaReserva(dados.percentualTaxaReserva());

        LogArena log = new LogArena();
        log.setAcao("Atualizacao");
        log.setData_hora(HorarioLocaSport.agoraUtc());
        log.setUsuario(usuario);
        log.setArena(arena);
        RegistroLog.preencher(log, RegistroLog.autor(usuario), "Arena atualizada.", null,
                null, "Sucesso", RegistroLog.arena(arena));
        logArenaRepository.save(log);
        return arenaRepository.save(arena);
    }

    public List<Arena> listarPorAdministrador(Usuario usuario) {
        if (!Autorizacao.painel(usuario)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return Autorizacao.global(usuario) ? arenaRepository.findAll() : arenaRepository.findByAdministrador(usuario);
    }

    @Transactional
    public void transferir(Long id, Usuario autor, Usuario destino, Long anterior) {
        Autorizacao.exigirGlobal(autor);
        if (!"Administrador".equalsIgnoreCase(destino.getPerfil()) || destino.getStatus() == null
                || !"Ativo".equalsIgnoreCase(destino.getStatus().getDescricao())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        Arena arena = arenaRepository.bloquear(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        Long atual = arena.getAdministrador() == null ? null : arena.getAdministrador().getId();
        if (!java.util.Objects.equals(atual, anterior)) throw new ResponseStatusException(HttpStatus.CONFLICT);
        if (destino.getId().equals(atual)) return;
        arena.setAdministrador(destino);
        registrarGestao(arena, autor, "Transferencia", "Responsável pela arena alterado.",
                atual == null ? null : atual.toString(), destino.getId().toString());
    }

    @Transactional
    public void situacao(Long id, Usuario autor, boolean ativa) {
        Autorizacao.exigirGlobal(autor);
        Arena arena = arenaRepository.bloquear(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        String antes = arena.getStatus() == null ? null : arena.getStatus().getDescricao();
        String depois = ativa ? "Ativa" : "Inativa";
        if (depois.equalsIgnoreCase(antes)) return;
        arena.setStatus(arenaStatusRepository.findByDescricaoIgnoreCase(depois).orElseThrow());
        registrarGestao(arena, autor, "AlteracaoStatus", ativa ? "Arena reativada." : "Arena suspensa.", antes, depois);
    }

    private void registrarGestao(Arena arena, Usuario autor, String acao, String texto, String antes, String depois) {
        var log = new LogArena();
        log.setArena(arena);
        log.setUsuario(autor);
        log.setAcao(acao);
        log.setData_hora(HorarioLocaSport.agoraUtc());
        RegistroLog.preencher(log, RegistroLog.autor(autor), texto, antes, depois, "Sucesso", RegistroLog.arena(arena));
        logArenaRepository.save(log);
    }

    private void validarCoordenadas(Arena arena) {

        BigDecimal latitude = arena.getLatitude();
        BigDecimal longitude = arena.getLongitude();

        if ((latitude == null && longitude != null)
                || (latitude != null && longitude == null)) {
            throw new IllegalArgumentException(
                    "Informe latitude e longitude juntas.");
        }

        if (latitude != null
                && (latitude.compareTo(BigDecimal.valueOf(-90)) < 0
                || latitude.compareTo(BigDecimal.valueOf(90)) > 0)) {
            throw new IllegalArgumentException(
                    "A latitude deve estar entre -90 e 90.");
        }

        if (longitude != null
                && (longitude.compareTo(BigDecimal.valueOf(-180)) < 0
                || longitude.compareTo(BigDecimal.valueOf(180)) > 0)) {
            throw new IllegalArgumentException(
                    "A longitude deve estar entre -180 e 180.");
        }
    }
}
