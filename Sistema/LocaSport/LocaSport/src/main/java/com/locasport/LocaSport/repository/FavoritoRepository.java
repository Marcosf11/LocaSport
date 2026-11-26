package com.locasport.LocaSport.repository;

import java.util.List;
import com.locasport.LocaSport.model.Favorito;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FavoritoRepository extends JpaRepository<Favorito, Long> {
    @Query("select f.quadra.id from Favorito f where f.usuario.id = :usuarioId")
    List<Long> listarIds(@Param("usuarioId") Long usuarioId);

    boolean existsByUsuarioIdAndQuadraId(Long usuarioId, Long quadraId);

    void deleteByUsuarioIdAndQuadraId(Long usuarioId, Long quadraId);
}
