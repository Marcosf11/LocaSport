package com.locasport.LocaSport.controller;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;

import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.Service.UsuarioService;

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
    public Usuario salvar(@RequestyBody Usuario usuario) {
        return usuarioService.salvar(usuario);
    }
    
    @PutMapping("/{id}")
    public Usuario atualiza(@PathVariable Long id, @RequestBody Usuario usuario) {
        return usuarioService.atualizar(id, usuario);
    }

    @DeleteMapping("/{id}")
    public void excluir(@PathVariable Long id) {
        usuarioService.excluir(id);
    }
}