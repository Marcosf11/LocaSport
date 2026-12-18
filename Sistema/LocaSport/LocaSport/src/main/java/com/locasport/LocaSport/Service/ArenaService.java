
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

        if (usuario == null || usuario.getId() == null || !"Administrador".equalsIgnoreCase(usuario.getPerfil())) {
            throw new IllegalArgumentException("Administrador obrigatório.");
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
        arena.setAdministrador(usuario);

        Arena arenaSalva = arenaRepository.save(arena);

        LogArena log = new LogArena();
        log.setAcao("Criacao");
        log.setData_hora(HorarioLocaSport.agoraUtc());
        log.setUsuario(usuario);
        log.setArena(arenaSalva);

        var detalhes = RegistroLog.arena(arenaSalva);
        detalhes.put("percentualTaxa", arenaSalva.getPercentualTaxaReserva());
        RegistroLog.preencher(log, RegistroLog.autor(usuario), "Arena criada.", null,
                status.getDescricao(), "Sucesso", detalhes);
        logArenaRepository.save(log);

        return arenaSalva;
    }

    @Transactional
    public Arena atualizar(Long id, EdicaoArena dados, Usuario usuario) {
        Arena arena = arenaRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!"Administrador".equalsIgnoreCase(usuario.getPerfil()) || usuario.getId() == null
                || arena.getAdministrador() == null || !usuario.getId().equals(arena.getAdministrador().getId())) {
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
        return arenaRepository.findByAdministrador(usuario);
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
