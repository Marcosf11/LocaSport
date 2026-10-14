
package com.locasport.LocaSport.repository;

import com.locasport.LocaSport.model.Reserva;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalTime;

public interface ReservaRepository extends JpaRepository<Reserva, Long> {

    @Query("""
        SELECT COUNT(r) > 0
        FROM Reserva r
        WHERE r.quadra.id = :quadraId
          AND r.data = :data
          AND r.Hora_Inicio < :horaFim
          AND r.Hora_Fim > :horaInicio
          AND LOWER(r.status.descricao) = 'ativo'
        """)
    boolean existeConflito(
            @Param("quadraId") Long quadraId,
            @Param("data") LocalDate data,
            @Param("horaInicio") LocalTime horaInicio,
            @Param("horaFim") LocalTime horaFim
    );
}
