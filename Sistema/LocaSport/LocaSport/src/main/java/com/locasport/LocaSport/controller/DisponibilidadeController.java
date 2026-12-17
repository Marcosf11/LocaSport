package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.Service.DisponibilidadeService;
import com.locasport.LocaSport.Service.FaixaQuadraService;
import com.locasport.LocaSport.Service.FaixaQuadraService.Faixa;
import com.locasport.LocaSport.dto.DisponibilidadeRequest;
import com.locasport.LocaSport.dto.DisponibilidadeResponse;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.UsuarioRepository;

import java.util.List;

import jakarta.validation.Valid;
import org.springframework.validation.annotation.Validated;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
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
    public void criarFaixas(@PathVariable Long quadraId, @Valid @NotEmpty @RequestBody List<@NotNull Faixa> dados,
            @AuthenticationPrincipal Jwt jwt) {
        faixas.criar(quadraId, dados, buscarUsuarioAutenticado(jwt));
    }

    @PutMapping("/quadras/{quadraId}/faixas/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void atualizarFaixa(@PathVariable Long quadraId, @PathVariable Long id,
            @Valid @RequestBody Faixa dados, @AuthenticationPrincipal Jwt jwt) {
        faixas.atualizar(quadraId, id, dados, buscarUsuarioAutenticado(jwt));
    }

    @DeleteMapping("/quadras/{quadraId}/faixas/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluirFaixa(@PathVariable Long quadraId, @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {
        faixas.excluir(quadraId, id, buscarUsuarioAutenticado(jwt));
    }

    @PostMapping("/disponibilidades")
    @ResponseStatus(HttpStatus.CREATED)
    public DisponibilidadeResponse criar(
            @Validated(DisponibilidadeRequest.Criacao.class) @RequestBody DisponibilidadeRequest disponibilidade,
            @AuthenticationPrincipal Jwt jwt) {

        Usuario usuario = buscarUsuarioAutenticado(jwt);

        return DisponibilidadeResponse.de(
                disponibilidadeService.salvar(disponibilidade.paraDisponibilidade(), usuario));
    }

    @PutMapping("/disponibilidades/{id}")
    public DisponibilidadeResponse atualizar(
            @PathVariable Long id,
            @Valid @RequestBody DisponibilidadeRequest disponibilidade,
            @AuthenticationPrincipal Jwt jwt) {

        Usuario usuario = buscarUsuarioAutenticado(jwt);

        return DisponibilidadeResponse.de(
                disponibilidadeService.atualizar(id, disponibilidade.paraDisponibilidade(), usuario));
    }

    @DeleteMapping("/disponibilidades/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {

        Usuario usuario = buscarUsuarioAutenticado(jwt);

        disponibilidadeService.excluir(id, usuario);
    }

    @GetMapping({"/disponibilidades", "/disponiveis"})
    public List<DisponibilidadeResponse> listarDisponiveis(@AuthenticationPrincipal Jwt jwt) {
        return disponibilidadeService.listarDisponibilidades(buscarUsuarioAutenticado(jwt)).stream()
                .map(DisponibilidadeResponse::de).toList();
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
}
