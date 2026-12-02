package com.locasport.LocaSport.repository;

import com.locasport.LocaSport.model.Usuario;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    Optional<Usuario> findByCpfIndice(String cpfIndice);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuario u where u.id = :id")
    Optional<Usuario> buscarPorIdComBloqueio(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuario u where u.cpfIndice = :indice")
    Optional<Usuario> buscarPorCpfComBloqueio(@Param("indice") String indice);

    boolean existsByCpfIndice(String cpfIndice);

    boolean existsByEmail(String email);

    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);

    boolean existsByPerfilIgnoreCase(String perfil);

    boolean existsByEmailIgnoreCase(String email);
}