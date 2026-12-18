package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.Service.Autorizacao;
import com.locasport.LocaSport.Service.UsuarioService;
import com.locasport.LocaSport.dto.MinhaContaRequest;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.UsuarioRepository;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/superadmin")
public class SuperAdminController {
    private final UsuarioRepository usuarios;
    private final UsuarioService contas;

    public SuperAdminController(UsuarioRepository usuarios, UsuarioService contas) {
        this.usuarios = usuarios;
        this.contas = contas;
    }

    private Usuario autor(Jwt jwt) {
        return Autorizacao.exigirGlobal(usuarios.findById(Long.valueOf(jwt.getSubject()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED)));
    }

    public record Administrador(Long id, String nome, String email, String telefone, boolean ativo) {
        static Administrador de(Usuario u) {
            return new Administrador(u.getId(), u.getNome(), u.getEmail(), u.getTelefone(),
                    u.getStatus() != null && "Ativo".equalsIgnoreCase(u.getStatus().getDescricao()));
        }
    }

    @GetMapping("/administradores")
    public List<Administrador> listar(@AuthenticationPrincipal Jwt jwt) {
        autor(jwt);
        return usuarios.findByPerfilIgnoreCaseOrderByNomeAscIdAsc("Administrador")
                .stream().map(Administrador::de).toList();
    }

    @GetMapping("/administradores/{id}")
    public Administrador consultar(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        autor(jwt);
        return usuarios.findById(id).filter(u -> "Administrador".equalsIgnoreCase(u.getPerfil()))
                .map(Administrador::de).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @PutMapping("/administradores/{id}")
    public Administrador editar(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @RequestBody MinhaContaRequest dados) {
        try {
            return Administrador.de(contas.gerenciarAdministrador(autor(jwt), id, dados, null));
        } catch (UsuarioService.EmailEmUsoException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "E-mail em uso.");
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    @PatchMapping("/administradores/{id}/{acao:desativar|reativar}")
    public Administrador situacao(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @PathVariable String acao) {
        return Administrador.de(contas.gerenciarAdministrador(autor(jwt), id, null, "reativar".equals(acao)));
    }
}
