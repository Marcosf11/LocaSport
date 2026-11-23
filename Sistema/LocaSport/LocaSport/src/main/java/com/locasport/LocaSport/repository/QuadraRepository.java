package com.locasport.LocaSport.repository;

import com.locasport.LocaSport.model.Quadra;

import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface QuadraRepository extends JpaRepository<Quadra, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT q FROM Quadra q WHERE q.id = :id")
    Optional<Quadra> buscarPorIdComBloqueio(@Param("id") Long id);

    List<Quadra> findByArenaId(Long arenaId);
}