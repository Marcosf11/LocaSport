
package com.locasport.LocaSport.repository;

import com.locasport.LocaSport.model.Pagamento;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PagamentoRepository extends JpaRepository<Pagamento, Long> {

    List<Pagamento> findByReserva_IdOrderByIdDesc(Long reservaId);

    interface FormaReserva {
        Long getReservaId();
        String getFormaPagamento();
    }

    @Query(value = """
            SELECT r.id AS reservaId, p.metodo_pagamento AS formaPagamento
            FROM reserva r JOIN pagamento p ON p.id = (
                SELECT p2.id FROM pagamento p2 WHERE p2.reserva_id = r.id
                ORDER BY (p2.data_confirmacao IS NOT NULL OR p2.data_estorno IS NOT NULL) DESC, p2.id DESC LIMIT 1
            )
            WHERE r.usuario_id = :usuarioId
            """, nativeQuery = true)
    List<FormaReserva> listarFormasDasReservas(@Param("usuarioId") Long usuarioId);

    boolean existsByReserva_Id(Long reservaId);

    boolean existsByReserva_IdAndStatus_DescricaoIgnoreCase(
            Long reservaId,
            String descricao);

    boolean existsByMercadoPagoOrderIdAndReserva_Usuario_Id(String mercadoPagoOrderId, Long usuarioId);

    @Query("SELECT p.reserva.id FROM Pagamento p WHERE p.id = :id")
    Optional<Long> buscarReservaPorPagamento(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Pagamento p WHERE p.id = :id")
    Optional<Pagamento> bloquearPorId(@Param("id") Long id);

    @Query("SELECT p.reserva.id FROM Pagamento p WHERE p.mercadoPagoOrderId = :orderId")
    Optional<Long> buscarReservaPorOrder(@Param("orderId") String orderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Pagamento p WHERE p.mercadoPagoOrderId = :orderId")
    Optional<Pagamento> bloquearPorOrder(@Param("orderId") String orderId);

    // Leitura corrente mesmo se a transação já tiver consultado a Order antes de bloquear a reserva.
    @Query(value = """
            SELECT p.id FROM log_reserva l JOIN pagamento p ON p.reserva_id = l.reserva_id
                AND JSON_UNQUOTE(JSON_EXTRACT(l.detalhes, '$.pagamentoId')) = CAST(p.id AS CHAR)
            WHERE l.reserva_id = :reservaId AND l.acao = 'ConfirmacaoPagamento'
                AND JSON_UNQUOTE(JSON_EXTRACT(l.detalhes, '$.simulado')) = 'false'
            FOR UPDATE
            """, nativeQuery = true)
    List<Long> buscarQuitacoesComBloqueio(@Param("reservaId") Long reservaId);

    @Query(value = """
            SELECT p.id FROM pagamento p JOIN pagamento_status st ON st.id = p.status_id
            WHERE p.reserva_id = :reservaId AND p.id <> :pagamentoId AND NOT p.aprovacao_simulada
                AND (p.data_confirmacao IS NOT NULL OR p.data_estorno IS NOT NULL
                    OR LOWER(st.descricao) IN ('aprovado', 'estornado'))
                AND NOT (p.data_estorno IS NOT NULL AND EXISTS (
                    SELECT 1 FROM log_pagamento l WHERE l.pagamento_id = p.id
                        AND l.acao = 'RecebimentoSemConfirmacaoDaReserva'))
            FOR UPDATE
            """, nativeQuery = true)
    List<Long> buscarOutrosRecebimentosComBloqueio(@Param("reservaId") Long reservaId,
            @Param("pagamentoId") Long pagamentoId);

    @Query("""
            SELECT p.reserva.id FROM Pagamento p
            WHERE p.reserva.usuario.id = :usuarioId AND p.metodoPagamento IN ('CARTAO_CREDITO', 'CARTAO_DEBITO')
              AND (:reservaId IS NULL OR p.reserva.id = :reservaId)
              AND LOWER(p.status.descricao) = 'pendente'
              AND LOWER(p.reserva.status.descricao) = 'pendente'
              AND p.dataExpiracao > :agora
            """)
    java.util.Set<Long> listarReservasComCartaoPendente(@Param("usuarioId") Long usuarioId,
            @Param("agora") LocalDateTime agora, @Param("reservaId") Long reservaId);

    Optional<Pagamento> findFirstByReserva_Id(Long reservaId);

    Optional<Pagamento> findFirstByReserva_IdAndStatus_DescricaoIgnoreCaseOrderByIdDesc(Long reservaId, String status);

    Optional<Pagamento> findFirstByReserva_IdAndReserva_Usuario_IdAndMetodoPagamentoInOrderByIdDesc(
            Long reservaId, Long usuarioId, List<String> metodos);

    Optional<Pagamento> findFirstByReserva_IdAndReserva_Usuario_IdAndMetodoPagamentoIgnoreCaseOrderByIdDesc(
            Long reservaId, Long usuarioId, String metodoPagamento);

    @Query("""
            SELECT p.reserva.id FROM Pagamento p
            WHERE p.reserva.usuario.id = :usuarioId
              AND (:reservaId IS NULL OR p.reserva.id = :reservaId)
              AND LOWER(p.metodoPagamento) = 'pix'
              AND LOWER(p.status.descricao) = 'pendente'
              AND LOWER(p.reserva.status.descricao) = 'pendente'
              AND p.reserva.dataExpiracao > :agora
              AND (p.dataExpiracao IS NULL OR p.dataExpiracao < p.dataCriacao OR p.dataExpiracao > :agora)
              AND p.qrCodePix IS NOT NULL AND p.qrCodePix <> ''
              AND p.id = (
                  SELECT MAX(ultimo.id) FROM Pagamento ultimo
                  WHERE ultimo.reserva = p.reserva AND LOWER(ultimo.metodoPagamento) = 'pix'
              )
            """)
    java.util.Set<Long> listarReservasComPixPendente(
            @Param("usuarioId") Long usuarioId,
            @Param("agora") LocalDateTime agora, @Param("reservaId") Long reservaId);

    // Uma operação já persistida tem seu próprio prazo, tentativas e revisão manual.
    @Query(value = """
            SELECT p.id FROM pagamento p JOIN pagamento_status st ON st.id=p.status_id
            JOIN reserva r ON r.id=p.reserva_id
            WHERE p.id > :ultimo AND p.mercado_pago_order_id IS NOT NULL
              AND NOT EXISTS (SELECT 1 FROM pagamento_operacao o
                              WHERE o.pagamento_id=p.id AND o.operacao='CANCELAR')
              AND ((LOWER(st.descricao)='pendente' AND
                    ((p.data_expiracao <= :agora AND (p.data_criacao IS NULL OR p.data_expiracao >= p.data_criacao))
                      OR r.data_expiracao <= :agora))
                OR (LOWER(st.descricao)='expirado' AND NOT EXISTS (
                    SELECT 1 FROM log_pagamento l WHERE l.pagamento_id=p.id
                    AND l.acao IN ('CobrancaEncerradaNoProvedor','CobrancaCanceladaReconciliada'))))
            ORDER BY p.id
            """, nativeQuery = true)
    List<Long> buscarCobrancasParaExpirar(@Param("agora") LocalDateTime agora,
            @Param("ultimo") Long ultimo, org.springframework.data.domain.Pageable pagina);

    @Query("""
            SELECT p.id FROM Pagamento p WHERE p.reserva.id = :reservaId
              AND LOWER(p.status.descricao) = 'pendente' ORDER BY p.id
            """)
    List<Long> buscarIdsPendentesDaReserva(@Param("reservaId") Long reservaId);

    @Query("""
            SELECT p.id FROM Pagamento p WHERE LOWER(p.status.descricao) = 'expirado'
              AND p.mercadoPagoOrderId IS NOT NULL AND (:reservaId IS NULL OR p.reserva.id = :reservaId)
              AND NOT EXISTS (SELECT l.id FROM LogPagamento l WHERE l.pagamento = p AND l.acao IN
                 ('CobrancaEncerradaNoProvedor', 'CobrancaCanceladaReconciliada'))
              ORDER BY p.id
            """)
    List<Long> buscarIdsExpiradosSemConfirmacao(@Param("reservaId") Long reservaId);
}
