package com.locasport.LocaSport.repository;

import com.locasport.LocaSport.model.LogPagamento;
import java.util.Collection;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LogPagamentoRepository extends JpaRepository<LogPagamento, Long>{

    boolean existsByPagamento_IdAndAcaoIn(Long pagamentoId, Collection<String> acoes);
    Optional<LogPagamento> findFirstByPagamento_IdAndAcaoOrderByIdDesc(Long pagamentoId, String acao);

    @Query(value = """
            SELECT JSON_UNQUOTE(JSON_EXTRACT(detalhes, '$.assinatura'))
            FROM log_pagamento WHERE pagamento_id = :id AND acao = 'PixPreparado'
            ORDER BY id LIMIT 1
            """, nativeQuery = true)
    Optional<String> buscarAssinaturaPix(@Param("id") Long pagamentoId);
}
