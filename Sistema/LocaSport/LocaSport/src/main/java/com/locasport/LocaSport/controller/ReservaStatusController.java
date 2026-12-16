
package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.model.ReservaStatus;
import com.locasport.LocaSport.repository.ReservaStatusRepository;

import com.locasport.LocaSport.Service.InicializacaoService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/reserva-status")
public class ReservaStatusController {

    private final InicializacaoService inicializacao;
    private final ReservaStatusRepository repository;

    public ReservaStatusController(
            ReservaStatusRepository repository, InicializacaoService inicializacao) {
        this.inicializacao = inicializacao;
        this.repository = repository;
    }

    @PostMapping("/cadastrar-padroes")
    public ResponseEntity<List<ReservaStatus>> cadastrarPadroes(@AuthenticationPrincipal Jwt jwt) {
        return inicializacao.comoAdministrador(jwt, this::inserirAusentes);
    }

    private ResponseEntity<List<ReservaStatus>> inserirAusentes() {

        List<String> descricoes = List.of(
                "Pendente",
                "Confirmada",
                "Recusada",
                "Cancelada"
        );

        for (String descricao : descricoes) {
            if (repository.findByDescricaoIgnoreCase(descricao).isEmpty()) {
                ReservaStatus status = new ReservaStatus();
                status.setDescricao(descricao);
                repository.save(status);
            }
        }

        return ResponseEntity.ok(repository.findAll());
    }
}
