package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.model.LogQuadra;
import com.locasport.LocaSport.model.Quadra;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.LogQuadraRepository;
import com.locasport.LocaSport.repository.QuadraRepository;

import java.time.LocalDateTime;

import org.springframework.stereotype.Service;

@Service 
public class QuadraService {
    private final QuadraRepository quadraRepository;
    private final LogQuadraRepository logQuadraRepository;

    public QuadraService(QuadraRepository quadraRepository, LogQuadraRepository logQuadraRepository) {
        this.quadraRepository = quadraRepository;
        this.logQuadraRepository = logQuadraRepository;
    }
    
    public Quadra Salvar( Quadra quadra, Usuario usuario) {
       
        Quadra quadraSalva = quadraRepository.save(quadra);

        LogQuadra log = new LogQuadra();
        log.setAcao("Criacao");
        log.setData_hora(LocalDateTime.now());
        log.setUsuario(usuario);
        log.setQuadra(quadraSalva);

        logQuadraRepository.save(log);
        return quadraSalva;
        
    }
}