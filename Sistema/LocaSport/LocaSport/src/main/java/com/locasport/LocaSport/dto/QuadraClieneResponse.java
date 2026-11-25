
package com.locasport.LocaSport.dto;

public record QuadraClienteResponse(
        Long id,
        String descricao,
        String fotoUrl,
        String nomeArena,
        String enderecoArena
) {
}
