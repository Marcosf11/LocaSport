package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.Service.Autorizacao;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestParam;
import com.locasport.LocaSport.Service.ArenaService;
import com.locasport.LocaSport.model.Arena;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.UsuarioRepository;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PathVariable;
import jakarta.validation.Valid;
import com.locasport.LocaSport.dto.EdicaoArena;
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

    @Transactional
    @PostMapping
    public Arena criar(
            @RequestBody Arena arena,
            @RequestParam(required = false) Long administradorId,
            @AuthenticationPrincipal Jwt jwt) {

        try {
            Usuario autor = administrador(jwt);
            if (!Autorizacao.global(autor) && administradorId != null) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
            return arenaService.salvar(arena, autor, Autorizacao.global(autor) ? responsavel(administradorId) : autor);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    private Usuario responsavel(Long id) {
        if (id == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selecione um administrador.");
        return usuarioRepository.buscarPorIdComBloqueio(id)
                .filter(u -> "Administrador".equalsIgnoreCase(u.getPerfil()) && u.getStatus() != null
                        && "Ativo".equalsIgnoreCase(u.getStatus().getDescricao()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Responsável inválido."));
    }

    public record Vinculo(Long id, String nome, Long administradorId, String situacao) {}
    public record Transferencia(Long administradorId, Long anterior) {}

    @GetMapping("/vinculos")
    @Transactional(readOnly = true)
    public java.util.List<Vinculo> vinculos(@AuthenticationPrincipal Jwt jwt) {
        var autor = Autorizacao.exigirGlobal(administrador(jwt));
        return arenaService.listarPorAdministrador(autor).stream().map(a -> new Vinculo(a.getId(), a.getNome(),
                a.getAdministrador() == null ? null : a.getAdministrador().getId(),
                a.getStatus() == null ? null : a.getStatus().getDescricao())).toList();
    }

    @PutMapping("/{id}/responsavel")
    @Transactional
    public void transferir(@PathVariable Long id, @RequestBody Transferencia dados, @AuthenticationPrincipal Jwt jwt) {
        var autor = Autorizacao.exigirGlobal(administrador(jwt));
        arenaService.transferir(id, autor, responsavel(dados.administradorId()), dados.anterior());
    }

    @PatchMapping("/{id}/{acao:suspender|reativar}")
    public void situacao(@PathVariable Long id, @PathVariable String acao, @AuthenticationPrincipal Jwt jwt) {
        arenaService.situacao(id, administrador(jwt), "reativar".equals(acao));
    }

    @PutMapping("/{id}")
    public Arena atualizar(@PathVariable Long id, @Valid @RequestBody EdicaoArena dados,
            @AuthenticationPrincipal Jwt jwt) {
        return arenaService.atualizar(id, dados, administrador(jwt));
    }

    private Usuario administrador(Jwt jwt) {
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
        || !Autorizacao.painel(usuario)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Somente administradores podem gerenciar arenas.");
        }

        return usuario;
    }

    @GetMapping
    public java.util.List<Arena> listar(@AuthenticationPrincipal Jwt jwt) {
        return arenaService.listarPorAdministrador(administrador(jwt));
    }
}
