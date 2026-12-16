
package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.model.PagamentoStatus;
import com.locasport.LocaSport.repository.PagamentoStatusRepository;

import com.locasport.LocaSport.Service.InicializacaoService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/pagamento-status")
public class PagamentoStatusController {

    private final InicializacaoService inicializacao;
    private final PagamentoStatusRepository repository;

    public PagamentoStatusController(
            PagamentoStatusRepository repository, InicializacaoService inicializacao) {
        this.inicializacao = inicializacao;
        this.repository = repository;
    }

    @PostMapping("/cadastrar-padroes")
    public ResponseEntity<List<PagamentoStatus>> cadastrarPadroes(@AuthenticationPrincipal Jwt jwt) {
        return inicializacao.comoAdministrador(jwt, this::inserirAusentes);
    }

    private ResponseEntity<List<PagamentoStatus>> inserirAusentes() {

        List<String> descricoes = List.of(
                "Pendente",
                "Aprovado",
                "Recusado",
                "Estornado"
        );

        for (String descricao : descricoes) {
            if (repository.findByDescricaoIgnoreCase(descricao).isEmpty()) {
                PagamentoStatus status = new PagamentoStatus();
                status.setDescricao(descricao);
                repository.save(status);
            }
        }

        return ResponseEntity.ok(repository.findAll());
    }
}
