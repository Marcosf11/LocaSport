package com.locasport.LocaSport.dto;

public record AlterarSenhaRequest(String senhaAtual, String novaSenha, String confirmarSenha) {
    @Override
    public String toString() {
        return "AlterarSenhaRequest";
    }
}
