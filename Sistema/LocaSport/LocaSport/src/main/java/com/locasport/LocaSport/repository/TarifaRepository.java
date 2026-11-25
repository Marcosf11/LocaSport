package com.locasport.LocaSport.repository;
import com.locasport.LocaSport.model.DiaSemana;
import com.locasport.LocaSport.model.Tarifa;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;


public interface TarifaRepository extends JpaRepository<Tarifa, Long>{
    
    List<Tarifa> findByQuadraId(Long quadraId);
    
    List<Tarifa> findByQuadraIdAndFlAtivoTrue(Long id);

    List<Tarifa> findByQuadraIdAndDiaSemanaAndFlAtivoTrue(Long id, DiaSemana diasemana);

    void deleteByQuadraId(Long quadraId);
}