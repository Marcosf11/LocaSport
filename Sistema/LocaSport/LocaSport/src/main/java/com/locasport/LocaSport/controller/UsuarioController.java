
package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.Service.UsuarioService;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.UsuarioRepository;
import com.locasport.LocaSport.dto.CadastroRequest;
import com.locasport.LocaSport.dto.UsuarioResponse;
import com.locasport.LocaSport.dto.MinhaContaRequest;
import com.locasport.LocaSport.dto.MinhaContaResponse;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.CacheControl;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.sql.SQLException;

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

    @ExceptionHandler(UsuarioService.EmailEmUsoException.class)
    public ResponseEntity<String> emailEmUso(UsuarioService.EmailEmUsoException erro) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(erro.getMessage());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<String> conflitoDeUnicidade(DataIntegrityViolationException erro) {
        for (Throwable causa = erro; causa != null; causa = causa.getCause()) {
            if (causa instanceof SQLException sql && sql.getErrorCode() == 1062) {
                return ResponseEntity.status(HttpStatus.CONFLICT)
                        .body("Não foi possível salvar. Verifique se o e-mail ou CPF já está em uso.");
            }
        }
        throw erro;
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
                && "Administrador".equalsIgnoreCase(usuario.getPerfil());
    }

    // Cadastro público: o perfil sempre será Cliente.
    @PostMapping
    public ResponseEntity<?> cadastrar(@RequestBody CadastroRequest dados) {
        try {
            validarConfirmacaoSenha(dados);
            validarCamposObrigatorios(dados);

            Usuario usuario = new Usuario();
            usuario.setNome(dados.nome());
            usuario.setEmail(dados.email());
            usuario.setCpf(dados.cpf());
            usuario.setSenha(dados.senha());
            usuario.setTelefone(dados.telefone());

            usuario.setId(null);
            usuario.setCpfIndice(null);
            usuario.setStatus(null);
            usuario.setPerfil("Cliente");

            Usuario salvo = usuarioService.salvar(usuario, null);

            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(converterParaResponse(salvo));

        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    @GetMapping("/me")
    public ResponseEntity<?> minhaConta(@AuthenticationPrincipal Jwt jwt) {
        Usuario usuario = obterUsuarioAutenticado(jwt);
        if (usuario == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(MinhaContaResponse.de(usuario));
    }

    @PatchMapping("/me")
    public ResponseEntity<?> atualizarMinhaConta(@AuthenticationPrincipal Jwt jwt,
                                                  @RequestBody MinhaContaRequest dados) {
        try {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .body(usuarioService.atualizarMinhaConta(jwt, dados));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> buscarPorId(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {

        Usuario autenticado = obterUsuarioAutenticado(jwt);

        if (autenticado == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body("Usuário não autenticado ou não encontrado.");
        }

        if (!autenticado.getId().equals(id)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body("Você só pode consultar sua própria conta.");
        }

        return ResponseEntity.ok(converterParaResponse(autenticado));
    }

    // Usuários atualizam a própria conta.
    @PutMapping("/{id}")
    public ResponseEntity<?> atualizar(
            @PathVariable Long id,
            @RequestBody Usuario dados,
            @AuthenticationPrincipal Jwt jwt) {

        Usuario autenticado = obterUsuarioAutenticado(jwt);

        if (autenticado == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body("Usuário não autenticado ou não encontrado.");
        }

        if (!autenticado.getId().equals(id)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        try {
            Usuario atualizado =
                    usuarioService.atualizar(id, dados, autenticado);

            return ResponseEntity.ok(converterParaResponse(atualizado));

        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());

        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(e.getMessage());
        }
    }

    // Somente um administrador existente pode cadastrar outro.
    @PostMapping("/administrador")
    public ResponseEntity<?> cadastrarAdministrador(
            @RequestBody CadastroRequest dados,
            @AuthenticationPrincipal Jwt jwt) {

        Usuario autenticado = obterUsuarioAutenticado(jwt);

        if (autenticado == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body("Usuário não autenticado ou não encontrado.");
        }

        if (!ehAdministrador(autenticado)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body("Somente um Administrador pode cadastrar outro Administrador.");
        }

        try {
            validarCamposObrigatorios(dados);
            validarConfirmacaoSenha(dados);

            Usuario usuario = new Usuario();
            usuario.setNome(dados.nome());
            usuario.setEmail(dados.email());
            usuario.setCpf(dados.cpf());
            usuario.setSenha(dados.senha());
            usuario.setTelefone(dados.telefone());

            usuario.setId(null);
            usuario.setCpfIndice(null);
            usuario.setStatus(null);
            usuario.setPerfil("Administrador");

            Usuario salvo = usuarioService.salvarAdministrador(
                    usuario, autenticado);

            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(converterParaResponse(salvo));

        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());

        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(e.getMessage());
        }
    }

    private void validarConfirmacaoSenha(CadastroRequest dados) {
        if (dados == null
                || dados.senha() == null
                || dados.confirmarSenha() == null
                || !dados.senha().equals(dados.confirmarSenha())) {

            throw new IllegalArgumentException(
                    "A senha e a confirmação de senha não coincidem.");
        }
    }

    private void validarCamposObrigatorios(CadastroRequest dados) {
        if (dados == null
                || dados.nome() == null || dados.nome().isBlank()
                || dados.email() == null || dados.email().isBlank()
                || dados.cpf() == null || dados.cpf().isBlank()
                || dados.senha() == null || dados.senha().isBlank()
                || dados.confirmarSenha() == null
                || dados.confirmarSenha().isBlank()
                || dados.telefone() == null || dados.telefone().isBlank()) {

            throw new IllegalArgumentException(
                    "Todos os campos do cadastro são obrigatórios.");
        }
    }

    private UsuarioResponse converterParaResponse(Usuario usuario) {
        return new UsuarioResponse(
                usuario.getId(),
                usuario.getNome(),
                usuario.getEmail(),
                usuario.getPerfil(),
                usuario.getStatus() != null
                        ? usuario.getStatus().getDescricao()
                        : null);
    }
}
