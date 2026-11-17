package com.locasport.LocaSport.repository;

import com.locasport.LocaSport.model.Usuario;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    Optional<Usuario> findByCpfIndice(String cpfIndice);

    boolean existsByCpfIndice(String cpfIndice);

    boolean existsByEmail(String email);

    boolean existsByEmailAndIdNot(String email, Long id);

    boolean existsByPerfilIgnoreCase(String perfil);

    boolean existsByEmailIgnoreCase(String email);
}