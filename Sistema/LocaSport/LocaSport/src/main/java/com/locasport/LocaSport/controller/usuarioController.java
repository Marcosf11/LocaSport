package com.locasport.LocaSport.controller;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;

import com.locasport.LocaSport.Service.UsuarioService;
import com.locasport.LocaSport.model.Usuario;

@RestController
@RequestMapping("/usuarios")
public class usuarioController {

    @Autowired
    private UsuarioService usuarioService;

    @GetMapping
    public List<Usuario> listarTodos() {
        return usuarioService.listarTodos();
    }

    @GetMapping("/{id}")
    public Usuario buscarporId(@PathVariable Long id) {
        return usuarioService.buscarporId(id);
    }

    @PostMapping
    public Usuario salvar(@RequestBody Usuario usuario, @RequestParam Long usuarioOrigem) {
        Usuario origem = usuarioService.buscarporId(usuarioOrigem);

        return usuarioService.salvar(usuario, origem);
    }
     @PutMapping("/{id}")
    public Usuario atualiza(
            @PathVariable Long id,
            @RequestBody Usuario usuario,
            @RequestParam Long usuarioOrigem) {

        Usuario origem = usuarioService.buscarporId(usuarioOrigem);

        return usuarioService.atualizar(id, usuario, origem);
    }

    @DeleteMapping("/{id}")
    public void excluir(
            @PathVariable Long id,
            @RequestParam Long usuarioOrigem) {

        Usuario origem = usuarioService.buscarporId(usuarioOrigem);

        usuarioService.excluir(id, origem);
    }
}