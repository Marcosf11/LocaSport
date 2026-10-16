
package com.locasport.LocaSport.repository;

import com.locasport.LocaSport.model.PagamentoStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PagamentoStatusRepository
        extends JpaRepository<PagamentoStatus, Long> {

    Optional<PagamentoStatus> findByDescricaoIgnoreCase(String descricao);
}
