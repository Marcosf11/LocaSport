package com.locasport.LocaSport.repository;

import com.locasport.LocaSport.model.LogQuadra;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LogQuadraRepository extends JpaRepository<LogQuadra, Long> {

    List<LogQuadra> findByQuadra_Id(Long quadraId);
}