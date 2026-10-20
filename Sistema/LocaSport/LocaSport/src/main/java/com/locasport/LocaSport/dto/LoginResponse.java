package com.locasport.LocaSport.dto;

public record LoginResponse(
        String accessToken,
        String tokenType,
        long expiresIn,
        Long usuarioId,
        String nome,
        String perfil
) {
}