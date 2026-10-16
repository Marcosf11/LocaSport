package com.locasport.LocaSport.repository;

import com.locasport.LocaSport.model.ReservaStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ReservaStatusRepository
        extends JpaRepository<ReservaStatus, Long> {

    Optional<ReservaStatus> findByDescricaoIgnoreCase(String descricao);
}