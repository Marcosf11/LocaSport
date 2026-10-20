package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.model.Disponibilidade;
import com.locasport.LocaSport.model.LogDisponibilidade;
import com.locasport.LocaSport.model.Reserva;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.DisponibilidadeRepository;
import com.locasport.LocaSport.repository.LogDisponibilidadeRepository;
import java.util.List;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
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

    public void validarDisponibilidade(Reserva reserva) {
        if(reserva.getQuadra() == null
                || reserva.getQuadra().getId() == null
                || reserva.getData() == null
                || reserva.getHora_Inicio() == null
                || reserva.getHora_Fim() == null
                || !reserva.getHora_Fim().isAfter(reserva.getHora_Inicio())) {
                    throw new IllegalArgumentException("Informe a quadra, a data e um período válido.");
                }

                DayOfWeek dia = reserva.getData().getDayOfWeek();

                String diaSemana = switch (dia) {
                    case MONDAY -> "SEGUNDA_FEIRA";
                    case TUESDAY -> "TERCA_FEIRA";
                    case WEDNESDAY -> "QUARTA_FEIRA";
                    case THURSDAY -> "QUINTA_FEIRA";
                    case FRIDAY -> "SEXTA_FEIRA";
                    case SATURDAY -> "SABADO";
                    case SUNDAY -> "DOMINGO";
                };

                List<Disponibilidade> intervalos = 
                    disponibilidadeRepository.buscarIntervalosDisponiveis(
                        reserva.getQuadra().getId(), diaSemana);
                
                boolean disponivel = intervalos.stream().anyMatch(d -> 
                    !reserva.getHora_Inicio().isBefore(d.getHora_Inicio())
                    && !reserva.getHora_Fim().isAfter(d.getHoraFim()));

                if(!disponivel) {
                    throw new IllegalArgumentException("Quadra não disponível nesse dia e horario.");
                }    
    }

    public java.util.List<Disponibilidade> listarDisponibilidades() {
        return disponibilidadeRepository.findByFlAtivoTrueAndDisponivelTrue();
    }
}
