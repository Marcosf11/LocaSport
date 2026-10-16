
package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.Service.PagamentoService;
import com.locasport.LocaSport.model.Pagamento;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.UsuarioRepository;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/pagamentos")
public class PagamentoController {

    private final PagamentoService pagamentoService;
    private final UsuarioRepository usuarioRepository;

    public PagamentoController(
            PagamentoService pagamentoService,
            UsuarioRepository usuarioRepository) {
        this.pagamentoService = pagamentoService;
        this.usuarioRepository = usuarioRepository;
    }

    @PostMapping("/usuario/{usuarioId}")
    public Pagamento criar(
            @RequestBody Pagamento pagamento,
            @PathVariable Long usuarioId) {

        Usuario usuario = usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Usuário não encontrado."));

        try {
            return pagamentoService.salvar(pagamento, usuario);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    @PostMapping("/{pagamentoId}/usuario/{usuarioId}/simular")
    public Pagamento simular(
            @PathVariable Long pagamentoId,
            @PathVariable Long usuarioId,
            @RequestParam boolean aprovado) {

        Usuario usuario = usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Usuário não encontrado."));

        try {
            return pagamentoService.simularResultado(
                    pagamentoId, usuario, aprovado);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }
}
