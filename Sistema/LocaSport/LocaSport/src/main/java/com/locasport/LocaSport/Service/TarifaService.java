
package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.config.HorarioLocaSport;

import com.locasport.LocaSport.model.LogTarifa;
import com.locasport.LocaSport.model.Tarifa;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.model.DiaSemana;
import com.locasport.LocaSport.repository.LogTarifaRepository;
import com.locasport.LocaSport.repository.TarifaRepository;

import java.util.List;
import java.util.ArrayList;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalTime;

@Service
public class TarifaService {

    private final TarifaRepository tarifaRepository;
    private final LogTarifaRepository logTarifaRepository;

    public TarifaService(
            TarifaRepository tarifaRepository,
            LogTarifaRepository logTarifaRepository) {
        this.tarifaRepository = tarifaRepository;
        this.logTarifaRepository = logTarifaRepository;
    }

    @Transactional
    public Tarifa salvar(Tarifa tarifa, Usuario usuario) {

        Tarifa tarifaSalva = tarifaRepository.save(tarifa);

        LogTarifa log = new LogTarifa();
        log.setAcao("Criacao");
        log.setDataHora(HorarioLocaSport.agoraUtc());
        log.setUsuario(usuario);
        log.setTarifa(tarifaSalva);

        logTarifaRepository.save(log);

        return tarifaSalva;
    }

    @Transactional 
    public Tarifa atualizar(Long id, Tarifa dadosAtualizados, Usuario usuario) {
        Tarifa tarifaExistente = tarifaRepository.findById(id).orElseThrow(() ->
            new RuntimeException("Tarifa não encontrada"));
        
        tarifaExistente.setDiaSemana(dadosAtualizados.getDiaSemana());
        tarifaExistente.setHora_Inicio(dadosAtualizados.getHora_Inicio());
        tarifaExistente.setHoraFim(dadosAtualizados.getHoraFim());
        tarifaExistente.setValor(dadosAtualizados.getValor());
        tarifaExistente.setQuadra(dadosAtualizados.getQuadra());

        Tarifa tarifaAtualizada = tarifaRepository.save(tarifaExistente);

        LogTarifa log = new LogTarifa();
        log.setAcao("Atualizacao");
        log.setDataHora(HorarioLocaSport.agoraUtc());
        log.setUsuario(usuario);
        log.setTarifa(tarifaAtualizada);

        logTarifaRepository.save(log);

        return tarifaAtualizada;
    }

    @Transactional
    public void excluir(Long id, Usuario usuario) {
        Tarifa tarifa = tarifaRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Tarifa não encontrada"));

        if (!tarifa.isFlAtivo()) {
            throw new RuntimeException("Tarifa já está inativa");
        }

        tarifa.setFlAtivo(false);
        tarifaRepository.save(tarifa);

        LogTarifa log = new LogTarifa();
        log.setAcao("Exclusao");
        log.setDataHora(HorarioLocaSport.agoraUtc());
        log.setUsuario(usuario);
        log.setTarifa(tarifa);

        logTarifaRepository.save(log);
    }

    public List<Tarifa> listarPorQuadra(Long quadraId) {
        return tarifaRepository.findByQuadraIdAndFlAtivoTrue(quadraId);
    }

    public List<Tarifa> listarPorQuadraEDia(Long quadraId, DiaSemana dia_Semana){
        return tarifaRepository.findByQuadraIdAndDiaSemanaAndFlAtivoTrue(quadraId, dia_Semana);
    }

    public List<LocalTime> listarHorariosDeInicio(
        Long quadraId,
        DiaSemana diaSemana,
        int duracaoHoras) {

        if(duracaoHoras <= 0) {
        throw new IllegalArgumentException("A duração deve ser maior que zero");
        }

        List<Tarifa> tarifas = tarifaRepository.findByQuadraIdAndDiaSemanaAndFlAtivoTrue(quadraId, diaSemana);

        List<LocalTime> horarios = new ArrayList<>();

        for(Tarifa tarifa : tarifas) {
            LocalTime inicio = tarifa.getHora_Inicio();
            LocalTime fim = tarifa.getHoraFim();

            while(!inicio.plusHours(duracaoHoras).isAfter(fim)){
                if(!horarios.contains(inicio)) {
                    horarios.add(inicio);
                }
                inicio = inicio.plusHours(1);
            }
            
        }

        horarios.sort(LocalTime::compareTo);

        return horarios;

    }
}