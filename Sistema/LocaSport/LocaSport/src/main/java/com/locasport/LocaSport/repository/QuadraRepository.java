package com.locasport.LocaSport.repository;

import com.locasport.LocaSport.model.Quadra;

import jakarta.persistence.LockModeType;

import java.time.LocalDate;
import java.time.LocalTime;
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

    @Query("""
            SELECT COUNT(q)
            FROM Quadra q
            WHERE q.arena.administrador.id = :administradorId
              AND LOWER(q.status.descricao) = 'ativa'
            """)
    long contarQuadrasAtivas(@Param("administradorId") Long administradorId);

    @Query("""
            SELECT COUNT(q)
            FROM Quadra q
            WHERE q.arena.administrador.id = :administradorId
              AND LOWER(q.status.descricao) IN ('interditada', 'inativa')
            """)
    long contarQuadrasBloqueadas(@Param("administradorId") Long administradorId);

    @Query("""
            SELECT COUNT(q)
            FROM Quadra q
            WHERE q.arena.administrador.id = :administradorId
              AND LOWER(q.status.descricao) = 'ativa'
              AND EXISTS (
                  SELECT r.id
                  FROM Reserva r
                  WHERE r.quadra = q
                    AND r.data = :hoje
                    AND r.Hora_Inicio <= :horaAtual
                    AND r.Hora_Fim > :horaAtual
                    AND LOWER(r.status.descricao) <> 'cancelada'
              )
            """)
    long contarQuadrasOcupadas(
            @Param("administradorId") Long administradorId,
            @Param("hoje") LocalDate hoje,
            @Param("horaAtual") LocalTime horaAtual);
}