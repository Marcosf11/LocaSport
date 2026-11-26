
package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.repository.QuadraStatusRepository;
import com.locasport.LocaSport.model.QuadraStatus;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/quadra-status")
public class QuadraStatusController {

    private final QuadraStatusRepository repository;

    public QuadraStatusController(QuadraStatusRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    public List<QuadraStatus> listar() {
        return repository.findAll().stream()
                .filter(status -> !QuadraStatus.Tipo.EXCLUIDA.getDescricao().equalsIgnoreCase(status.getDescricao()))
                .toList();
    }
}

