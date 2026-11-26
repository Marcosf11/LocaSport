
package com.locasport.LocaSport.repository;

import com.locasport.LocaSport.model.Pagamento;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PagamentoRepository extends JpaRepository<Pagamento, Long> {

    boolean existsByReserva_Id(Long reservaId);

    boolean existsByReserva_IdAndStatus_DescricaoIgnoreCase(
            Long reservaId,
            String descricao);

    Optional<Pagamento> findByMercadoPagoOrderId(String mercadoPagoOrderId);

    Optional<Pagamento> findFirstByReserva_Id(Long reservaId);

    Optional<Pagamento> findFirstByReserva_IdAndReserva_Usuario_IdAndMetodoPagamentoIgnoreCaseOrderByIdDesc(
            Long reservaId, Long usuarioId, String metodoPagamento);

    @Query("""
            SELECT p.reserva.id FROM Pagamento p
            WHERE p.reserva.usuario.id = :usuarioId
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
            @Param("agora") LocalDateTime agora);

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
