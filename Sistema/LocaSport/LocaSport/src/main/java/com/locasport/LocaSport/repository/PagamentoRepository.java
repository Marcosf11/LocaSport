
package com.locasport.LocaSport.repository;

import com.locasport.LocaSport.model.Pagamento;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import com.locasport.LocaSport.model.PagamentoStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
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

    @Modifying
    @Query("UPDATE Pagamento p SET p.status = :expirado WHERE p.id = :id AND p.status.id = :pendenteId")
    int expirarPagamentoPendente(@Param("id") Long id, @Param("pendenteId") Long pendenteId,
            @Param("expirado") PagamentoStatus expirado);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Pagamento p WHERE p.id = :id")
    Optional<Pagamento> bloquearPorId(@Param("id") Long id);

    @Query("SELECT p.reserva.id FROM Pagamento p WHERE p.mercadoPagoOrderId = :orderId")
    Optional<Long> buscarReservaPorOrder(@Param("orderId") String orderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Pagamento p WHERE p.mercadoPagoOrderId = :orderId")
    Optional<Pagamento> bloquearPorOrder(@Param("orderId") String orderId);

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

    @Query("""
            SELECT p
            FROM Pagamento p
            WHERE LOWER(p.status.descricao) = 'pendente'
              AND (
                  (p.dataExpiracao IS NOT NULL AND p.dataExpiracao <= :agora
                      AND (p.dataCriacao IS NULL OR p.dataExpiracao >= p.dataCriacao))
                  OR
                  (p.reserva.dataExpiracao IS NOT NULL
                      AND p.reserva.dataExpiracao <= :agora)
              )
            """)
    List<Pagamento> buscarPagamentosPendentesExpirados(
            @Param("agora") LocalDateTime agora);
}
