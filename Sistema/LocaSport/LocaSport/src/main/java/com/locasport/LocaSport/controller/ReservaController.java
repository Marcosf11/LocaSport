package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.model.Reserva;
import com.locasport.LocaSport.Service.ReservaService;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.UsuarioRepository;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.PathVariable;

@RestController

public class ReservaController {

    private final ReservaService reservaService;
    private final UsuarioRepository usuarioRepository;

    public ReservaController(ReservaService reservaService, UsuarioRepository usuarioRepository) {
        this.reservaService = reservaService;
        this.usuarioRepository = usuarioRepository;
    }

    @PostMapping("/reservas/usuario/{usuarioId}")
    public Reserva criar(@RequestBody Reserva reserva, @PathVariable Long usuarioId){
        Usuario usuario = usuarioRepository.findById(usuarioId).orElseThrow();
        return reservaService.salvar(reserva, usuario);
    }

}