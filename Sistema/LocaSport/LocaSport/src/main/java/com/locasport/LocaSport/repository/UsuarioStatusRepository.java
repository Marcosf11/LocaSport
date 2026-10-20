package com.locasport.LocaSport.repository;

import com.locasport.LocaSport.model.UsuarioStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UsuarioStatusRepository
        extends JpaRepository<UsuarioStatus, Long> {

    Optional<UsuarioStatus> findByDescricaoIgnoreCase(String descricao);
}