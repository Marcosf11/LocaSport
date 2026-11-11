
package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.Service.UsuarioService;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.UsuarioRepository;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import com.locasport.LocaSport.dto.CadastroRequest;
import com.locasport.LocaSport.dto.UsuarioResponse;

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

    // Apenas administradores podem listar todos os usuários.
    @GetMapping
    public ResponseEntity<?> listarTodos(
            @AuthenticationPrincipal Jwt jwt) {

        Usuario autenticado = obterUsuarioAutenticado(jwt);

        if (autenticado == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body("Usuário não autenticado ou não encontrado.");
        }

        if (!ehAdministrador(autenticado)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body("Apenas administradores podem listar todos os usuários.");
        }

        return ResponseEntity.ok(
                usuarioService.listarTodos()
                        .stream()
                        .map(this::converterParaResponse)
                        .toList());
    }

    // Administradores podem consultar qualquer usuário.
    // Clientes podem consultar apenas a própria conta.
    @GetMapping("/{id}")
    public ResponseEntity<?> buscarPorId(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {

        Usuario autenticado = obterUsuarioAutenticado(jwt);

        if (autenticado == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body("Usuário não autenticado ou não encontrado.");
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

        return ResponseEntity.ok(converterParaResponse(usuario));
    }

    // Usuários podem atualizar a própria conta.
    // Somente administradores podem alterar perfil e status.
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

        boolean administrador = ehAdministrador(autenticado);
        boolean propriaConta = autenticado.getId().equals(id);

        if (!administrador && !propriaConta) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body("Você só pode atualizar sua própria conta.");
        }

        if (!administrador) {
            dados.setPerfil(null);
            dados.setStatus(null);
        }

        try {
            Usuario atualizado = usuarioService.atualizar(id, dados, autenticado);

            return ResponseEntity.ok(converterParaResponse(atualizado));

        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());

        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(e.getMessage());
        }
    }

    // Somente administradores podem excluir usuários.
    @DeleteMapping("/{id}")
    public ResponseEntity<?> excluir(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {

        Usuario autenticado = obterUsuarioAutenticado(jwt);

        if (autenticado == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body("Usuário não autenticado ou não encontrado.");
        }

        if (!ehAdministrador(autenticado)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body("Apenas administradores podem excluir usuários.");
        }

        try {
            usuarioService.excluir(id, autenticado);
            return ResponseEntity.noContent().build();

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
        if (dados.senha() == null || dados.confirmarSenha() == null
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
                || dados.confirmarSenha() == null || dados.confirmarSenha().isBlank()) {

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
