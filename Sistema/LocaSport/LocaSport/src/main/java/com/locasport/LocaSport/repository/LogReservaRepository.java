package com.locasport.LocaSport.repository;

import com.locasport.LocaSport.model.LogReserva;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LogReservaRepository extends JpaRepository<LogReserva, Long> {
    boolean existsByReserva_IdAndAcao(Long reservaId, String acao);
}
