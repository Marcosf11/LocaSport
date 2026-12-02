package com.locasport.LocaSport.dto;

import com.locasport.LocaSport.model.Usuario;

public record MinhaContaResponse(String nome, String email, String telefone, String perfil, EnderecoConta endereco) {

    public static MinhaContaResponse de(Usuario usuario) {
        return new MinhaContaResponse(usuario.getNome(), usuario.getEmail(), usuario.getTelefone(),
                usuario.getPerfil(), EnderecoConta.de(usuario.getEnderecoConta()));
    }
}
