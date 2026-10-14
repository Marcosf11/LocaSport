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

    public Disponibilidade atualizar(Long id, Disponibilidade dadosatualizados, Usuario usuario) {
        Disponibilidade disponibilidade = disponibilidadeRepository.findById(id)
            .orElseThrow(() ->
                new RuntimeException("Disponibilidade não encontrada"));

        disponibilidade.setDia_semana(dadosatualizados.getDia_semana());
        disponibilidade.setHora_Inicio(dadosatualizados.getHora_Inicio());
        disponibilidade.setHoraFim(dadosatualizados.getHoraFim());
        disponibilidade.setDisponivel(dadosatualizados.isDisponivel());
        disponibilidade.setQuadra(dadosatualizados.getQuadra());
        
        Disponibilidade atualizada = disponibilidadeRepository.save(disponibilidade);
        
        LogDisponibilidade log = new LogDisponibilidade();
        log.setAcao("Atualizacao");
        log.setData_hora(LocalDateTime.now());
        log.setUsuario(usuario);
        log.setDisponibilidade(atualizada);

        logDisponibilidadeRepository.save(log);

        return atualizada;
    }

    public void excluir(Long id, Usuario usuario) {

        Disponibilidade disponibilidade = disponibilidadeRepository.findById(id)
                .orElseThrow(() ->
                        new RuntimeException("Disponibilidade não encontrada"));
    
        if (!disponibilidade.isFlAtivo()) {
            throw new RuntimeException("Disponibilidade já está inativa");
        }
    
        disponibilidade.setFlAtivo(false);
        disponibilidadeRepository.save(disponibilidade);
    
        LogDisponibilidade log = new LogDisponibilidade();
        log.setAcao("Exclusao");
        log.setData_hora(LocalDateTime.now());
        log.setUsuario(usuario);
        log.setDisponibilidade(disponibilidade);
    
        logDisponibilidadeRepository.save(log);
    }

    public java.util.List<Disponibilidade> listarDisponibilidades() {
        return disponibilidadeRepository.findByFlAtivoTrueAndDisponivelTrue();
    }
}
