package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.Service.DisponibilidadeService;
import com.locasport.LocaSport.model.Disponibilidade;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.UsuarioRepository;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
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

    @PutMapping("/{id}/usuario/{usuarioId}")
    public Disponibilidade atualizar(@PathVariable Long id, @PathVariable Long usuarioId, @RequestBody  Disponibilidade disponibilidade) {
        Usuario usuario = usuarioRepository.findById(usuarioId)
            .orElseThrow(() -> 
                new RuntimeException("Usuário não encontrado"));
        
        return disponibilidadeService.atualizar(id, disponibilidade, usuario);        
    }

    @DeleteMapping("/{id}/usuario/{usuarioId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable Long id,
        @PathVariable Long usuarioId) {

            Usuario usuario = usuarioRepository.findById(usuarioId)
                    .orElseThrow(() ->
                            new RuntimeException("Usuário não encontrado"));
        
            disponibilidadeService.excluir(id, usuario);
        }

    
@GetMapping("/disponiveis")
public List<Disponibilidade> listarDisponiveis() {
    return disponibilidadeService.listarDisponibilidades();
}
    
}