
package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.Service.Autorizacao;
import com.locasport.LocaSport.Service.QuadraService;
import com.locasport.LocaSport.model.Quadra;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.UsuarioRepository;
import com.locasport.LocaSport.Service.AzureStorageService;
import com.locasport.LocaSport.dto.QuadraClienteResponse;

import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/quadras")
public class QuadraController {

    private final QuadraService quadraService;
    private final UsuarioRepository usuarioRepository;
    private final AzureStorageService azureStorageService;

    public QuadraController(
            QuadraService quadraService,
            UsuarioRepository usuarioRepository,
            AzureStorageService azureStorageService) {

        this.quadraService = quadraService;
        this.usuarioRepository = usuarioRepository;
        this.azureStorageService = azureStorageService;
    }

    @PostMapping
    public Quadra criar(
            @RequestBody Quadra quadra,
            @AuthenticationPrincipal Jwt jwt) {

        Usuario usuario = buscarUsuarioAutenticado(jwt);

        try {
            return quadraService.salvar(quadra, usuario);
        } catch (IllegalArgumentException e) {
            throw tratarErro(e);
        }
    }

    @GetMapping("/arena/{arenaId}")
    public List<Quadra> listarPorArena(
            @PathVariable Long arenaId,
            @AuthenticationPrincipal Jwt jwt) {

        Usuario usuario = buscarUsuarioAutenticado(jwt);

        try {
            return quadraService.listarPorArena(arenaId, usuario);
        } catch (IllegalArgumentException e) {
            throw tratarErro(e);
        }
    }

    @GetMapping("/{id}")
    public Quadra buscarPorId(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {

        Usuario usuario = buscarUsuarioAutenticado(jwt);

        try {
            return quadraService.buscarPorId(id, usuario);
        } catch (IllegalArgumentException e) {
            throw tratarErro(e);
        }
    }

    public record ImpactoInterdicao(int reservasAfetadas) {}

    @GetMapping("/{id}/impacto-interdicao")
    public ImpactoInterdicao impacto(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        try {
            return new ImpactoInterdicao(quadraService.impactoInterdicao(id, buscarUsuarioAutenticado(jwt)));
        } catch (IllegalArgumentException e) {
            throw tratarErro(e);
        }
    }

    public static class AtualizacaoQuadra extends Quadra {
        public boolean herdarTaxaArena;
        public String motivoInterdicao;
        public Integer quantidade;
    }

    @PutMapping("/{id}")
    public Quadra atualizar(
            @PathVariable Long id,
            @RequestBody AtualizacaoQuadra quadra,
            @AuthenticationPrincipal Jwt jwt) {

        Usuario usuario = buscarUsuarioAutenticado(jwt);

        try {
            return quadraService.atualizar(id, quadra, usuario, quadra.motivoInterdicao, quadra.quantidade, quadra.herdarTaxaArena);
        } catch (IllegalArgumentException e) {
            throw tratarErro(e);
        }
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void desativar(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {

        Usuario usuario = buscarUsuarioAutenticado(jwt);

        try {
            quadraService.desativar(id, usuario);
        } catch (IllegalArgumentException e) {
            throw tratarErro(e);
        }
    }

    @PostMapping("/{id}/foto")
    public Quadra enviarFoto(
            @PathVariable Long id,
            @RequestParam("arquivo") MultipartFile arquivo,
            @AuthenticationPrincipal Jwt jwt) throws IOException {

        Usuario usuario = buscarUsuarioAutenticado(jwt);

        try {
            Quadra quadra = quadraService.buscarPorId(id, usuario);
            String fotoUrl = azureStorageService.enviarImagem(arquivo);
            quadra.setFotoUrl(fotoUrl);
            return quadraService.atualizar(id, quadra, usuario);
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
                || mensagem.startsWith("Somente clientes")
                || mensagem.startsWith("Você não tem permissão"))) {

            return new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    mensagem);
        }

        return new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                mensagem != null ? mensagem : "Não foi possível processar a solicitação.");
    }

    @GetMapping("/dashboard/situacao")
    public java.util.Map<String, Long> obterSituacaoQuadras(
            @AuthenticationPrincipal Jwt jwt) {

        Usuario usuario = buscarUsuarioAutenticado(jwt);

        if (!Autorizacao.painel(usuario)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        try {
            return quadraService.obterSituacaoQuadras(usuario.getId());
        } catch (IllegalArgumentException e) {
            throw tratarErro(e);
        }
    }

    @DeleteMapping("/{id}/excluir")
    public ResponseEntity<ProblemDetail> excluir(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {

        Usuario usuario = buscarUsuarioAutenticado(jwt);

        try {
            quadraService.excluir(id, usuario);
            return ResponseEntity.noContent().build();
        } catch (IllegalArgumentException e) {
            ResponseStatusException erro = tratarErro(e);
            return ResponseEntity.status(erro.getStatusCode()).body(erro.getBody());
        }
    }

    @GetMapping("/disponiveis")
    public List<QuadraClienteResponse> listarDisponiveis(
            @AuthenticationPrincipal Jwt jwt) {

        Usuario usuario = buscarUsuarioAutenticado(jwt);

        try {
            return quadraService.listarDisponiveisParaCliente(usuario);
        } catch (IllegalArgumentException e) {
            throw tratarErro(e);
        }
    }
}
