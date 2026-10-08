package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.model.Disponibilidade;
import com.locasport.LocaSport.model.LogDisponibilidade;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.DisponibilidadeRepository;
import com.locasport.LocaSport.repository.LogDisponibilidadeRepository;

import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
public class DisponibilidadeService {

    private final DisponibilidadeRepository disponibilidadeRepository;
    private final LogDisponibilidadeRepository logDisponibilidadeRepository;

    public DisponibilidadeService(
            DisponibilidadeRepository disponibilidadeRepository,
            LogDisponibilidadeRepository logDisponibilidadeRepository) {

        this.disponibilidadeRepository = disponibilidadeRepository;
        this.logDisponibilidadeRepository = logDisponibilidadeRepository;
    }

    public Disponibilidade salvar(
            Disponibilidade disponibilidade,
            Usuario usuario) {

        Disponibilidade disponibilidadeSalva =
                disponibilidadeRepository.save(disponibilidade);

        LogDisponibilidade log = new LogDisponibilidade();

        log.setAcao("Criacao");
        log.setData_hora(LocalDateTime.now());
        log.setUsuario(usuario);
        log.setDisponibilidade(disponibilidadeSalva);

        logDisponibilidadeRepository.save(log);

        return disponibilidadeSalva;
    }
}
