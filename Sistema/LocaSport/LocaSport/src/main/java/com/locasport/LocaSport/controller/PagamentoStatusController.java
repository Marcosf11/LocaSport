
package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.model.PagamentoStatus;
import com.locasport.LocaSport.repository.PagamentoStatusRepository;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/pagamento-status")
public class PagamentoStatusController {

    private final PagamentoStatusRepository repository;

    public PagamentoStatusController(
            PagamentoStatusRepository repository) {
        this.repository = repository;
    }

    @PostMapping("/cadastrar-padroes")
    public ResponseEntity<List<PagamentoStatus>> cadastrarPadroes() {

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
