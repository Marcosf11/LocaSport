package com.locasport.LocaSport.repository;
import com.locasport.LocaSport.model.Disponibilidade;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;


public interface DisponibilidadeRepository extends JpaRepository<Disponibilidade, Long>{

    List<Disponibilidade> findByFlAtivoTrueAndDisponivelTrue();

}

