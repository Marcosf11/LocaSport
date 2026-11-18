package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.Service.ArenaService;
import com.locasport.LocaSport.model.Arena;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.UsuarioRepository;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/arenas")
public class ArenaController {

    private final ArenaService arenaService;
    private final UsuarioRepository usuarioRepository;

    public ArenaController(
            ArenaService arenaService,
            UsuarioRepository usuarioRepository) {

        this.arenaService = arenaService;
        this.usuarioRepository = usuarioRepository;
    }

    @PostMapping
    public Arena criar(
            @RequestBody Arena arena,
            @AuthenticationPrincipal Jwt jwt) {

        if (jwt == null || jwt.getSubject() == null) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Usuário não autenticado.");
        }

        final Long usuarioId;

        try {
            usuarioId = Long.valueOf(jwt.getSubject());
        } catch (NumberFormatException e) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Token de autenticação inválido.");
        }

        Usuario usuario = usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Usuário autenticado não encontrado."));

        if (usuario.getPerfil() == null
        || !"Administrador".equalsIgnoreCase(usuario.getPerfil())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Somente administradores podem cadastrar arenas.");
        }

        try {
            return arenaService.salvar(arena, usuario);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    e.getMessage());
        }
    }

    @GetMapping
public java.util.List<Arena> listar(
        @AuthenticationPrincipal Jwt jwt) {

    if (jwt == null || jwt.getSubject() == null) {
        throw new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "Usuário não autenticado.");
    }

    Long usuarioId = Long.valueOf(jwt.getSubject());

    Usuario usuario = usuarioRepository.findById(usuarioId)
            .orElseThrow(() -> new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Usuário autenticado não encontrado."));

    if (usuario.getPerfil() == null
            || !"Administrador".equalsIgnoreCase(usuario.getPerfil())) {
        throw new ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "Somente administradores podem consultar arenas.");
    }

    return arenaService.listarPorAdministrador(usuario);
}
}