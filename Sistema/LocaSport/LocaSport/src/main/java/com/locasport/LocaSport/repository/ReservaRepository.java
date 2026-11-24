
package com.locasport.LocaSport.repository;

import com.locasport.LocaSport.model.Reserva;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Lock;
import java.util.Optional;
import java.util.List;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

public interface ReservaRepository extends JpaRepository<Reserva, Long> {

        @Query("""
                        SELECT COUNT(r) > 0
                        FROM Reserva r
                        WHERE r.quadra.id = :quadraId
                          AND r.data = :data
                          AND r.Hora_Inicio < :horaFim
                          AND r.Hora_Fim > :horaInicio
                          AND LOWER(r.status.descricao) IN ('pendente', 'confirmada', 'ativo')
                        """)
        boolean existeConflito(
                        @Param("quadraId") Long quadraId,
                        @Param("data") LocalDate data,
                        @Param("horaInicio") LocalTime horaInicio,
                        @Param("horaFim") LocalTime horaFim);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("SELECT r FROM Reserva r WHERE r.id = :id")
        Optional<Reserva> buscarPorIdComBloqueio(@Param("id") Long id);

        @Query("""
                        SELECT r
                        FROM Reserva r
                        WHERE LOWER(r.status.descricao) = 'pendente'
                          AND r.dataExpiracao IS NOT NULL
                          AND r.dataExpiracao <= :agora
                        """)
        List<Reserva> buscarReservasExpiradas(
                        @Param("agora") LocalDateTime agora);

        @Query("""
                        SELECT COUNT(r)
                        FROM Reserva r
                        WHERE r.data = :data
                          AND r.quadra.arena.administrador.id = :administradorId
                          AND LOWER(r.status.descricao) <> 'cancelada'
                        """)
        long contarReservasHojePorAdministrador(
                        @Param("data") LocalDate data,
                        @Param("administradorId") Long administradorId);

        @Query("""
                        SELECT COUNT(r)
                        FROM Reserva r
                        WHERE r.quadra.arena.administrador.id = :administradorId
                          AND LOWER(r.status.descricao) = 'pendente'
                        """)
        long contarReservasPendentesPorAdministrador(
                        @Param("administradorId") Long administradorId);

        @Query("""
                        SELECT r.data, COUNT(r)
                        FROM Reserva r
                        WHERE r.quadra.arena.administrador.id = :administradorId
                          AND r.data BETWEEN :inicio AND :fim
                          AND LOWER(r.status.descricao) <> 'cancelada'
                        GROUP BY r.data
                        ORDER BY r.data
                        """)
        List<Object[]> contarReservasPorDiaNaSemana(
                        @Param("administradorId") Long administradorId,
                        @Param("inicio") LocalDate inicio,
                        @Param("fim") LocalDate fim);

        @Query("""
                        SELECT r
                        FROM Reserva r
                        WHERE r.quadra.arena.administrador.id = :administradorId
                          AND (
                              r.data > :hoje
                              OR (r.data = :hoje AND r.Hora_Inicio >= :horaAtual)
                          )
                          AND LOWER(r.status.descricao) <> 'cancelada'
                        ORDER BY r.data ASC, r.Hora_Inicio ASC
                        """)
        List<Reserva> buscarProximasReservasPorAdministrador(
                        @Param("administradorId") Long administradorId,
                        @Param("hoje") LocalDate hoje,
                        @Param("horaAtual") LocalTime horaAtual);

}
