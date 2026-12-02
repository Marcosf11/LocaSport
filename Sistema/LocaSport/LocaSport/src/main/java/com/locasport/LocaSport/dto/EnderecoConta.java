package com.locasport.LocaSport.dto;

import com.locasport.LocaSport.model.EnderecoUsuario;

public record EnderecoConta(String cep, String logradouro, String numero, String complemento,
                           String bairro, String cidade, String uf) {

    public static EnderecoConta de(EnderecoUsuario endereco) {
        if (endereco == null) {
            return null;
        }
        return new EnderecoConta(endereco.getCep(), endereco.getLogradouro(), endereco.getNumero(),
                endereco.getComplemento(), endereco.getBairro(), endereco.getCidade(), endereco.getUf());
    }
}
