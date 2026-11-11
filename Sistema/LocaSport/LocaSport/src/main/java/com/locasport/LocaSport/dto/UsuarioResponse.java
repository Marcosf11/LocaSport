package com.locasport.LocaSport.dto;

public record UsuarioResponse(
        Long id,
        String nome,
        String email,
        String perfil,
        String status
) {
}