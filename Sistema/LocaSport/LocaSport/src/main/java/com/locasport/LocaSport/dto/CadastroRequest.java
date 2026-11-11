
package com.locasport.LocaSport.dto;

public record CadastroRequest(
        String nome,
        String email,
        String cpf,
        String senha,
        String confirmarSenha
) {
}