
package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.model.Arena;
import com.locasport.LocaSport.model.ArenaStatus;
import com.locasport.LocaSport.model.LogArena;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.ArenaRepository;
import com.locasport.LocaSport.repository.ArenaStatusRepository;
import com.locasport.LocaSport.repository.LogArenaRepository;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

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

        if (arena.getStatus() == null
                || arena.getStatus().getId() == null) {
            throw new IllegalArgumentException(
                    "Selecione o status da arena.");
        }

        ArenaStatus status = arenaStatusRepository
                .findById(arena.getStatus().getId())
                .orElseThrow(() -> new IllegalArgumentException(
                        "O status selecionado não existe."));

        // Verifica se o status pertence ao enum definido
        status.getTipo();

        arena.setStatus(status);
        arena.setAdministrador(usuario);

        Arena arenaSalva = arenaRepository.save(arena);

        LogArena log = new LogArena();
        log.setAcao("Criacao");
        log.setData_hora(LocalDateTime.now());
        log.setUsuario(usuario);
        log.setArena(arenaSalva);

        logArenaRepository.save(log);

        return arenaSalva;

    }

    public List<Arena> listarPorAdministrador(Usuario usuario) {
        return arenaRepository.findByAdministrador(usuario);
    }
}
