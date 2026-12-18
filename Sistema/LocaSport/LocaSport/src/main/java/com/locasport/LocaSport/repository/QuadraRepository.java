
package com.locasport.LocaSport.repository;

import com.locasport.LocaSport.dto.QuadraClienteResponse;
import com.locasport.LocaSport.model.Quadra;
import com.locasport.LocaSport.model.Tarifa;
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

    @Query("""
            SELECT q FROM Quadra q
            LEFT JOIN q.status s
            WHERE q.arena.id = :arenaId AND (s.descricao IS NULL OR LOWER(s.descricao) <> 'excluída')
            ORDER BY q.descricao, q.id
            """)
    List<Quadra> listarVisiveisPorArena(@Param("arenaId") Long arenaId);

    @Query("""
            SELECT q FROM Quadra q
            JOIN FETCH q.arena a
            LEFT JOIN FETCH q.status s
            WHERE (a.administrador.id = :administradorId OR EXISTS (SELECT gestor.id FROM Usuario gestor WHERE gestor.id = :administradorId AND LOWER(gestor.perfil) = 'superadmin'))
              AND (s.descricao IS NULL OR LOWER(s.descricao) <> 'excluída')
            ORDER BY a.nome, a.id, q.descricao, q.id
            """)
    List<Quadra> listarParaAgenda(@Param("administradorId") Long administradorId);

    @Query("""
            SELECT COUNT(q)
            FROM Quadra q
            WHERE (q.arena.administrador.id = :administradorId OR EXISTS (SELECT gestor.id FROM Usuario gestor WHERE gestor.id = :administradorId AND LOWER(gestor.perfil) = 'superadmin'))
              AND LOWER(q.status.descricao) = 'ativa'
            """)
    long contarQuadrasAtivas(@Param("administradorId") Long administradorId);

    @Query("""
            SELECT COUNT(q)
            FROM Quadra q
            WHERE (q.arena.administrador.id = :administradorId OR EXISTS (SELECT gestor.id FROM Usuario gestor WHERE gestor.id = :administradorId AND LOWER(gestor.perfil) = 'superadmin'))
              AND LOWER(q.status.descricao) IN ('interditada', 'inativa')
            """)
    long contarQuadrasBloqueadas(@Param("administradorId") Long administradorId);

    @Query("""
            SELECT COUNT(q)
            FROM Quadra q
            WHERE (q.arena.administrador.id = :administradorId OR EXISTS (SELECT gestor.id FROM Usuario gestor WHERE gestor.id = :administradorId AND LOWER(gestor.perfil) = 'superadmin'))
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

    @Query("""
        SELECT new com.locasport.LocaSport.dto.QuadraClienteResponse(
            q.id,
            q.descricao,
            q.fotoUrl,
            a.nome,
            a.endereco,
            a.latitude,
            a.longitude,
            (
                SELECT MIN(t.valor)
                FROM Tarifa t
                WHERE t.quadra = q
                  AND t.flAtivo = true
            ),
            q.modalidade,
            a.id,
            (SELECT AVG(av.nota) FROM Avaliacao av WHERE av.quadra = q),
            (SELECT COUNT(av) FROM Avaliacao av WHERE av.quadra = q)
        )
        FROM Quadra q
        JOIN q.arena a
        JOIN q.status qs
        JOIN a.status ast
        WHERE LOWER(qs.descricao) = 'ativa'
          AND LOWER(ast.descricao) = 'ativa'
        ORDER BY a.nome, q.descricao
        """)
    List<QuadraClienteResponse> listarQuadrasDisponiveis();
 }
