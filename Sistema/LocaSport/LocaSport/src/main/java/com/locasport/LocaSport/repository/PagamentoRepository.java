
package com.locasport.LocaSport.repository;

import com.locasport.LocaSport.model.Pagamento;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PagamentoRepository extends JpaRepository<Pagamento, Long> {

    boolean existsByReserva_Id(Long reservaId);

    boolean existsByReserva_IdAndStatus_DescricaoIgnoreCase(
            Long reservaId,
            String descricao
    );

    Optional<Pagamento> findByMercadoPagoOrderId(String mercadoPagoOrderId);
}
