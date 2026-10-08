package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.Service.ArenaService;
import com.locasport.LocaSport.model.Arena;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.UsuarioRepository;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.PathVariable;

@RestController
public class ArenaController {

    private final ArenaService arenaService;
    private final UsuarioRepository usuarioRepository;

    public ArenaController(
            ArenaService arenaService,
            UsuarioRepository usuarioRepository) {

        this.arenaService = arenaService;
        this.usuarioRepository = usuarioRepository;
    }

    @PostMapping("/arenas/usuario/{usuarioId}")
    public Arena criar(
            @RequestBody Arena arena,
            @PathVariable Long usuarioId) {

        Usuario usuario = usuarioRepository.findById(usuarioId)
                .orElseThrow();

        return arenaService.Salvar(arena, usuario);
    }
}