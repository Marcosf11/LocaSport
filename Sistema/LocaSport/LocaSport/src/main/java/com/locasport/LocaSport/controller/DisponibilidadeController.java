package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.Service.DisponibilidadeService;
import com.locasport.LocaSport.Service.FaixaQuadraService;
import com.locasport.LocaSport.Service.FaixaQuadraService.Faixa;
import com.locasport.LocaSport.model.Disponibilidade;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.UsuarioRepository;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class DisponibilidadeController {

    private final DisponibilidadeService disponibilidadeService;
    private final UsuarioRepository usuarioRepository;
    private final FaixaQuadraService faixas;

    public DisponibilidadeController(
            DisponibilidadeService disponibilidadeService,
            UsuarioRepository usuarioRepository,
            FaixaQuadraService faixas) {

        this.disponibilidadeService = disponibilidadeService;
        this.usuarioRepository = usuarioRepository;
        this.faixas = faixas;
    }

    @PostMapping("/quadras/{quadraId}/faixas")
    @ResponseStatus(HttpStatus.CREATED)
    public void criarFaixas(@PathVariable Long quadraId, @RequestBody List<Faixa> dados,
            @AuthenticationPrincipal Jwt jwt) {
        faixas.criar(quadraId, dados, buscarUsuarioAutenticado(jwt));
    }

    @PutMapping("/quadras/{quadraId}/faixas/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void atualizarFaixa(@PathVariable Long quadraId, @PathVariable Long id,
            @RequestBody Faixa dados, @AuthenticationPrincipal Jwt jwt) {
        faixas.atualizar(quadraId, id, dados, buscarUsuarioAutenticado(jwt));
    }

    @DeleteMapping("/quadras/{quadraId}/faixas/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluirFaixa(@PathVariable Long quadraId, @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {
        faixas.excluir(quadraId, id, buscarUsuarioAutenticado(jwt));
    }

    @PostMapping("/disponibilidades")
    public Disponibilidade criar(
            @RequestBody Disponibilidade disponibilidade,
            @AuthenticationPrincipal Jwt jwt) {

        Usuario usuario = buscarUsuarioAutenticado(jwt);

        try {
            return disponibilidadeService.salvar(disponibilidade, usuario);
        } catch (IllegalArgumentException e) {
            throw tratarErro(e);
        }
    }

    @PutMapping("/disponibilidades/{id}")
    public Disponibilidade atualizar(
            @PathVariable Long id,
            @RequestBody Disponibilidade disponibilidade,
            @AuthenticationPrincipal Jwt jwt) {

        Usuario usuario = buscarUsuarioAutenticado(jwt);

        try {
            return disponibilidadeService.atualizar(
                    id, disponibilidade, usuario);
        } catch (IllegalArgumentException e) {
            throw tratarErro(e);
        }
    }

    @DeleteMapping("/disponibilidades/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {

        Usuario usuario = buscarUsuarioAutenticado(jwt);

        try {
            disponibilidadeService.excluir(id, usuario);
        } catch (IllegalArgumentException e) {
            throw tratarErro(e);
        }
    }

    @GetMapping("/disponiveis")
    public List<Disponibilidade> listarDisponiveis() {
        return disponibilidadeService.listarDisponibilidades();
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
