package com.locasport.LocaSport.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.locasport.LocaSport.model.LogQuadra;

public interface LogQuadraRepository
        extends JpaRepository<LogQuadra, Long> {

    List<LogQuadra> findByQuadraId(Long quadraId);
}