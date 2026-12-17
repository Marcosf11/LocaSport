
package com.locasport.LocaSport.repository;

import com.locasport.LocaSport.dto.IntervaloAgenda;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.locasport.LocaSport.model.BloqueioQuadra;

public interface BloqueioQuadraRepository
        extends JpaRepository<BloqueioQuadra, Long> {

    @Query("SELECT b.quadra.id FROM BloqueioQuadra b WHERE b.id = :id")
    Optional<Long> buscarQuadraId(@Param("id") Long id);

    List<BloqueioQuadra> findByQuadraIdAndFlAtivoTrueOrderByDataAscHoraInicioAsc(
            Long quadraId
    );

    List<BloqueioQuadra> findByQuadraIdAndFlAtivoTrueAndDataBetween(Long quadraId, LocalDate inicio, LocalDate fim);

    @Query("""
        SELECT COUNT(b) > 0
        FROM BloqueioQuadra b
        WHERE b.quadra.id = :quadraId
          AND b.data = :data
          AND b.flAtivo = true
          AND b.horaInicio < :horaFim
          AND b.horaFim > :horaInicio
    """)
    boolean existeConflito(
            @Param("quadraId") Long quadraId,
            @Param("data") LocalDate data,
            @Param("horaInicio") LocalTime horaInicio,
            @Param("horaFim") LocalTime horaFim
    );

    @Query("""
        SELECT new com.locasport.LocaSport.dto.IntervaloAgenda(b.horaInicio, b.horaFim)
        FROM BloqueioQuadra b
        WHERE b.quadra.id = :quadraId AND b.data = :data AND b.flAtivo = true
        """)
    List<IntervaloAgenda> bloqueiosDoDia(@Param("quadraId") Long quadraId, @Param("data") LocalDate data);

    void deleteByQuadraId(Long quadraId);
}
