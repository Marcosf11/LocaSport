
package com.locasport.LocaSport.repository;

import com.locasport.LocaSport.model.Disponibilidade;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.time.LocalTime;
import java.util.Optional;

public interface DisponibilidadeRepository
        extends JpaRepository<Disponibilidade, Long> {

    @Query("SELECT d.quadra.id FROM Disponibilidade d WHERE d.id = :id")
    Optional<Long> buscarQuadraId(@Param("id") Long id);

    @Query("""
            SELECT d FROM Disponibilidade d
            WHERE d.quadra.id = :quadraId
              AND LOWER(d.diaSemana) = LOWER(:diaSemana)
              AND d.flAtivo = true
              AND d.disponivel = true
            """)
    List<Disponibilidade> buscarIntervalosDisponiveis(
            @Param("quadraId") Long quadraId,
            @Param("diaSemana") String diaSemana);

    @Query("""
            SELECT d FROM Disponibilidade d
            WHERE (d.quadra.arena.administrador.id = :administradorId OR EXISTS (SELECT gestor.id FROM Usuario gestor WHERE gestor.id = :administradorId AND LOWER(gestor.perfil) = 'superadmin'))
              AND d.flAtivo = true AND d.disponivel = true
            """)
    List<Disponibilidade> listarDisponiveisPorAdministrador(@Param("administradorId") Long administradorId);

    boolean existsByQuadraIdAndDiaSemanaIgnoreCaseAndHoraInicioAndHoraFimAndFlAtivoTrue(
            Long quadraId, String dia, LocalTime inicio, LocalTime fim);

    boolean existsByQuadraIdAndDiaSemanaIgnoreCaseAndHoraInicioAndHoraFimAndFlAtivoTrueAndIdNot(
            Long quadraId, String dia, LocalTime inicio, LocalTime fim, Long id);

    @Modifying
    @Transactional
    @Query("""
            DELETE FROM Disponibilidade d
            WHERE d.quadra.id = :quadraId
            """)
    void excluirPorQuadraId(@Param("quadraId") Long quadraId);
}
