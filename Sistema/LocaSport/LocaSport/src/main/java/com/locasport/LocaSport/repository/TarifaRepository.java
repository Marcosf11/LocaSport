package com.locasport.LocaSport.repository;
import com.locasport.LocaSport.model.DiaSemana;
import com.locasport.LocaSport.model.Tarifa;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;


public interface TarifaRepository extends JpaRepository<Tarifa, Long>{
    
    List<Tarifa> findByQuadraId(Long quadraId);
    
    List<Tarifa> findByQuadraIdAndFlAtivoTrue(Long id);

    List<Tarifa> findByQuadraIdAndDiaSemanaAndFlAtivoTrue(Long id, DiaSemana diasemana);

    @Query("SELECT t.quadra.id FROM Tarifa t WHERE t.id = :id")
    Optional<Long> buscarQuadraId(@Param("id") Long id);

    @Query("""
            SELECT COUNT(t) > 0 FROM Tarifa t
            WHERE t.quadra.id = :quadraId AND t.diaSemana = :dia AND t.flAtivo = true
              AND (:idIgnorado IS NULL OR t.id <> :idIgnorado)
              AND t.horaInicio < t.horaFim AND t.horaInicio < :fim AND t.horaFim > :inicio
            """)
    boolean existeSobreposicao(@Param("quadraId") Long quadraId, @Param("dia") DiaSemana dia,
            @Param("inicio") LocalTime inicio, @Param("fim") LocalTime fim,
            @Param("idIgnorado") Long idIgnorado);

    void deleteByQuadraId(Long quadraId);
}
