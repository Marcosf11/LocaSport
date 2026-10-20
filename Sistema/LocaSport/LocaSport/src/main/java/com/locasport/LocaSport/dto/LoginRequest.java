package com.locasport.LocaSport.dto;

public record LoginRequest(
        String cpf,
        String senha
) {
}