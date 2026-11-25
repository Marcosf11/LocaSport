package com.locasport.LocaSport.dto;

import java.math.BigDecimal;

public record QuadraClienteResponse(
        Long id,
        String descricao,
        String fotoUrl,
        String nomeArena,
        String enderecoArena,
        BigDecimal preco,
        String modalidade
) {}