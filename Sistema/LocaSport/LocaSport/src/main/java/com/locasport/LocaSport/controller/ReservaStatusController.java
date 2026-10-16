
package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.model.ReservaStatus;
import com.locasport.LocaSport.repository.ReservaStatusRepository;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/reserva-status")
public class ReservaStatusController {

    private final ReservaStatusRepository repository;

    public ReservaStatusController(
            ReservaStatusRepository repository) {
        this.repository = repository;
    }

    @PostMapping("/cadastrar-padroes")
    public ResponseEntity<List<ReservaStatus>> cadastrarPadroes() {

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
