package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.Service.UsuarioService;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.UsuarioRepository;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/usuarios")
public class UsuarioController {

    private final UsuarioService usuarioService;
    private final UsuarioRepository usuarioRepository;

    public UsuarioController(
            UsuarioService usuarioService,
            UsuarioRepository usuarioRepository) {
        this.usuarioService = usuarioService;
        this.usuarioRepository = usuarioRepository;
    }

    private Usuario obterUsuarioAutenticado(Jwt jwt) {
        if (jwt == null || jwt.getSubject() == null) {
            return null;
        }

        try {
            Long id = Long.valueOf(jwt.getSubject());

            return usuarioRepository.findById(id).orElse(null);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private boolean ehAdministrador(Usuario usuario) {
        return usuario != null
                && usuario.getPerfil() != null
                && usuario.getPerfil().equalsIgnoreCase("adm");
    }

    @PostMapping
    public ResponseEntity<?> cadastrar(
            @RequestBody Usuario usuario) {
        try {
            // O cadastro público nunca pode escolher o próprio perfil.
            usuario.setId(null);
            usuario.setCpfIndice(null);
            usuario.setStatus(null);
            usuario.setPerfil("Cliente");

            Usuario salvo = usuarioService.salvar(usuario, null);

            return ResponseEntity.status(HttpStatus.CREATED).body(salvo);

        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    @GetMapping
    public ResponseEntity<?> listarTodos(
            @AuthenticationPrincipal Jwt jwt) {

        Usuario autenticado = obterUsuarioAutenticado(jwt);

        if (autenticado == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        if (!ehAdministrador(autenticado)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body("Apenas administradores podem listar todos os usuários.");
        }

        return ResponseEntity.ok(usuarioService.listarTodos());
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> buscarPorId(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {

        Usuario autenticado = obterUsuarioAutenticado(jwt);

        if (autenticado == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        if (!ehAdministrador(autenticado)
                && !autenticado.getId().equals(id)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body("Você só pode consultar sua própria conta.");
        }

        Usuario usuario = usuarioService.buscarporId(id);

        if (usuario == null) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(usuario);
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> atualizar(
            @PathVariable Long id,
            @RequestBody Usuario dados,
            @AuthenticationPrincipal Jwt jwt) {

        Usuario autenticado = obterUsuarioAutenticado(jwt);

        if (autenticado == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        boolean administrador = ehAdministrador(autenticado);
        boolean propriaConta = autenticado.getId().equals(id);

        if (!administrador && !propriaConta) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body("Você só pode atualizar sua própria conta.");
        }

        // Cliente não pode alterar o próprio perfil ou status.
        if (!administrador) {
            dados.setPerfil(null);
            dados.setStatus(null);
        }

        try {
            Usuario atualizado = usuarioService.atualizar(
                    id, dados, autenticado);

            return ResponseEntity.ok(atualizado);

        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> excluir(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {

        Usuario autenticado = obterUsuarioAutenticado(jwt);

        if (autenticado == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        if (!ehAdministrador(autenticado)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body("Apenas administradores podem excluir usuários.");
        }

        try {
            usuarioService.excluir(id, autenticado);

            return ResponseEntity.noContent().build();

        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }
}
