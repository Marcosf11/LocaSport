package com.locasport.LocaSport.repository;
import com.locasport.LocaSport.model.Pagamento;
import org.springframework.data.jpa.repository.JpaRepository;


public interface PagamentoRepository extends JpaRepository<Pagamento, Long> {
    
}