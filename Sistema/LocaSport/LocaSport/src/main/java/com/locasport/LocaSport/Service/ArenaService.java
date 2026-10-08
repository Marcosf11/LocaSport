package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.repository.LogArenaRepository;
import com.locasport.LocaSport.model.Arena;
import com.locasport.LocaSport.model.LogArena;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.ArenaRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
public class ArenaService {

    private final LogArenaRepository logArenaRepository;
    private final ArenaRepository arenaRepository;

    public ArenaService(LogArenaRepository logArenaRepository, ArenaRepository arenaRepository){
        this.logArenaRepository = logArenaRepository;
        this.arenaRepository = arenaRepository;

    }

    public Arena Salvar(Arena arena, Usuario usuario) {

        Arena arenaSalva = arenaRepository.save(arena);

        LogArena log = new LogArena();
        log.setAcao("Criacao");
        log.setData_hora(LocalDateTime.now());
        log.setUsuario(usuario);
        log.setArena(arenaSalva);

        logArenaRepository.save(log);

        return arenaSalva;
    }
}