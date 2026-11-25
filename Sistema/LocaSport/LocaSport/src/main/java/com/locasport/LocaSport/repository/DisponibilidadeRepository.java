
package com.locasport.LocaSport.repository;

import com.locasport.LocaSport.model.Disponibilidade;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;

public interface DisponibilidadeRepository extends JpaRepository<Disponibilidade, Long> {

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

    List<Disponibilidade> findByFlAtivoTrueAndDisponivelTrue();
    void deleteByQuadraId(Long quadraId);
}
