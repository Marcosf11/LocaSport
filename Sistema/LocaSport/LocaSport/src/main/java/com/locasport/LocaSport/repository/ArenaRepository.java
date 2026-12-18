
package com.locasport.LocaSport.repository;

import com.locasport.LocaSport.model.Arena;
import com.locasport.LocaSport.model.Usuario;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ArenaRepository extends JpaRepository<Arena, Long> {

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select a from Arena a where a.id = :id")
    java.util.Optional<Arena> bloquear(@org.springframework.data.repository.query.Param("id") Long id);

    List<Arena> findByAdministrador(Usuario administrador);

    List<Arena> findByLatitudeIsNotNullAndLongitudeIsNotNull();
}
