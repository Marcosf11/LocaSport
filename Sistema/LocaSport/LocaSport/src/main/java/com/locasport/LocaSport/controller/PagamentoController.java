package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.Service.PagamentoService;

import com.locasport.LocaSport.model.Pagamento;
import com.locasport.LocaSport.repository.UsuarioRepository;
import org.springframework.web.bind.annotation.RestController;
import com.locasport.LocaSport.model.Usuario;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@RestController
public class PagamentoController {

    private final PagamentoService pagamentoService;
    private final UsuarioRepository usuarioRepository;

    public PagamentoController(PagamentoService pagamentoService, UsuarioRepository usuarioRepository) {
        this.pagamentoService = pagamentoService;
        this.usuarioRepository = usuarioRepository;
    }

    @PostMapping("/pagamentos/usuario/{usuarioId}") 
    public Pagamento criar(@RequestBody Pagamento pagamento, @PathVariable Long usuarioId) {
        Usuario usuario = usuarioRepository.findById(usuarioId)
            .orElseThrow();
        return pagamentoService.salvar(pagamento, usuario);
    }
}