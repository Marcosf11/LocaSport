package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.model.ArenaStatus;
import com.locasport.LocaSport.repository.ArenaStatusRepository;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/arena-status")
public class ArenaStatusController {

    private final ArenaStatusRepository repository;

    public ArenaStatusController(ArenaStatusRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    public List<ArenaStatus> listar() {
        return repository.findAll();
    }
}