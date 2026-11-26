
package com.locasport.LocaSport.repository;

import com.locasport.LocaSport.model.Arena;
import com.locasport.LocaSport.model.Usuario;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ArenaRepository extends JpaRepository<Arena, Long> {

    List<Arena> findByAdministrador(Usuario administrador);

    List<Arena> findByLatitudeIsNotNullAndLongitudeIsNotNull();
}
