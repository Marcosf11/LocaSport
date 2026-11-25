package com.locasport.LocaSport.repository;
import com.locasport.LocaSport.model.Avaliacao;
import org.springframework.data.jpa.repository.JpaRepository;


public interface AvaliacaoRepository extends JpaRepository<Avaliacao, Long>{
    
    boolean existsByQuadraId(Long quadraId);
}