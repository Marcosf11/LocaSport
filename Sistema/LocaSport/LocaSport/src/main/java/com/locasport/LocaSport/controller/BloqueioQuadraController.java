
package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.model.BloqueioQuadra;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.UsuarioRepository;
import com.locasport.LocaSport.Service.BloqueioQuadraService;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/bloqueios")
public class BloqueioQuadraController {

    private final BloqueioQuadraService bloqueioService;
    private final UsuarioRepository usuarioRepository;

    public BloqueioQuadraController(
            BloqueioQuadraService bloqueioService,
            UsuarioRepository usuarioRepository) {

        this.bloqueioService = bloqueioService;
        this.usuarioRepository = usuarioRepository;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BloqueioQuadra criar(
            @RequestBody BloqueioQuadra bloqueio,
            @AuthenticationPrincipal Jwt jwt) {

        Usuario usuario = buscarUsuarioAutenticado(jwt);

        try {
            return bloqueioService.salvar(bloqueio, usuario);
        } catch (IllegalArgumentException e) {
            throw tratarErro(e);
        }
    }

    @GetMapping("/quadra/{quadraId}")
    public List<BloqueioQuadra> listarPorQuadra(
            @PathVariable Long quadraId,
            @AuthenticationPrincipal Jwt jwt) {

        Usuario usuario = buscarUsuarioAutenticado(jwt);

        try {
            return bloqueioService.listarPorQuadra(
                    quadraId, usuario);
        } catch (IllegalArgumentException e) {
            throw tratarErro(e);
        }
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {

        Usuario usuario = buscarUsuarioAutenticado(jwt);

        try {
            bloqueioService.excluir(id, usuario);
        } catch (IllegalArgumentException e) {
            throw tratarErro(e);
        }
    }

    private Usuario buscarUsuarioAutenticado(Jwt jwt) {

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

        return usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Usuário autenticado não encontrado."));
    }

    private ResponseStatusException tratarErro(
            IllegalArgumentException e) {

        String mensagem = e.getMessage();

        if (mensagem != null
                && (mensagem.startsWith("Somente administradores")
                || mensagem.startsWith("Você não tem permissão"))) {

            return new ResponseStatusException(
                    HttpStatus.FORBIDDEN, mensagem);
        }

        return new ResponseStatusException(
                HttpStatus.BAD_REQUEST, mensagem);
    }
}
