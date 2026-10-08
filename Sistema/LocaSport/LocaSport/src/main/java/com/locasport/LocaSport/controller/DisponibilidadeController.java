package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.Service.DisponibilidadeService;
import com.locasport.LocaSport.model.Disponibilidade;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.UsuarioRepository;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class DisponibilidadeController {

    private final DisponibilidadeService disponibilidadeService;
    private final UsuarioRepository usuarioRepository;

    public DisponibilidadeController(
            DisponibilidadeService disponibilidadeService,
            UsuarioRepository usuarioRepository) {

        this.disponibilidadeService = disponibilidadeService;
        this.usuarioRepository = usuarioRepository;
    }

    @PostMapping("/disponibilidades/usuario/{usuarioId}")
    public Disponibilidade criar(
            @RequestBody Disponibilidade disponibilidade,
            @PathVariable Long usuarioId) {

        Usuario usuario = usuarioRepository.findById(usuarioId)
                .orElseThrow();

        return disponibilidadeService.salvar(disponibilidade, usuario);
    }
}