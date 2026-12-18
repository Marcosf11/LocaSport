package com.locasport.LocaSport.repository;

import com.locasport.LocaSport.model.ArenaStatus;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ArenaStatusRepository
        extends JpaRepository<ArenaStatus, Long> {
    java.util.Optional<ArenaStatus> findByDescricaoIgnoreCase(String descricao);
}
