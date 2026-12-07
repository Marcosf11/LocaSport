
package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.config.HorarioLocaSport;

import com.locasport.LocaSport.model.LogTarifa;
import com.locasport.LocaSport.model.Quadra;
import com.locasport.LocaSport.model.Tarifa;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.model.DiaSemana;
import com.locasport.LocaSport.repository.LogTarifaRepository;
import com.locasport.LocaSport.repository.TarifaRepository;
import com.locasport.LocaSport.repository.QuadraRepository;
import java.util.Map;

import java.util.List;
import java.util.ArrayList;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalTime;

@Service
public class TarifaService {

    private final TarifaRepository tarifaRepository;
    private final LogTarifaRepository logTarifaRepository;
    private final QuadraRepository quadras;

    public TarifaService(
            TarifaRepository tarifaRepository,
            LogTarifaRepository logTarifaRepository,
            QuadraRepository quadras) {
        this.quadras = quadras;
        this.tarifaRepository = tarifaRepository;
        this.logTarifaRepository = logTarifaRepository;
    }

    @Transactional
    public Tarifa salvar(Tarifa tarifa, Usuario usuario) {
        validarAdministrador(usuario);
        Quadra quadra = buscarQuadraDoAdministrador(tarifa.getQuadra(), usuario);

        tarifa.setId(null);
        tarifa.setQuadra(quadra);
        Tarifa tarifaSalva = tarifaRepository.save(tarifa);

        registrarLog(tarifaSalva, usuario, "Criacao", "Tarifa criada.", Map.of());

        return tarifaSalva;
    }

    @Transactional
    public Tarifa atualizar(Long id, Tarifa dadosAtualizados, Usuario usuario) {
        validarAdministrador(usuario);
        Tarifa tarifaExistente = buscarTarifa(id);
        buscarQuadraDoAdministrador(tarifaExistente.getQuadra(), usuario);
        Quadra destino = buscarQuadraDoAdministrador(dadosAtualizados.getQuadra(), usuario);

        var antes = dadosTarifa(tarifaExistente);
        tarifaExistente.setDiaSemana(dadosAtualizados.getDiaSemana());
        tarifaExistente.setHora_Inicio(dadosAtualizados.getHora_Inicio());
        tarifaExistente.setHoraFim(dadosAtualizados.getHoraFim());
        tarifaExistente.setValor(dadosAtualizados.getValor());
        tarifaExistente.setQuadra(destino);

        Tarifa tarifaAtualizada = tarifaRepository.save(tarifaExistente);

        registrarLog(tarifaAtualizada, usuario, "Atualizacao", "Tarifa alterada.", antes);

        return tarifaAtualizada;
    }

    @Transactional
    public void excluir(Long id, Usuario usuario) {
        validarAdministrador(usuario);
        Tarifa tarifa = buscarTarifa(id);
        buscarQuadraDoAdministrador(tarifa.getQuadra(), usuario);

        if (!tarifa.isFlAtivo()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Tarifa já está inativa.");
        }

        var antes = dadosTarifa(tarifa);
        tarifa.setFlAtivo(false);
        tarifaRepository.save(tarifa);

        registrarLog(tarifa, usuario, "Exclusao", "Tarifa desativada.", antes);
    }

    private void validarAdministrador(Usuario usuario) {
        if (usuario == null || usuario.getId() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        if (!"Administrador".equalsIgnoreCase(usuario.getPerfil())) {
            throw new AccessDeniedException("Somente administradores podem gerenciar tarifas.");
        }
    }

    private Tarifa buscarTarifa(Long id) {
        return tarifaRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tarifa não encontrada."));
    }

    private Quadra buscarQuadraDoAdministrador(Quadra referencia, Usuario usuario) {
        if (referencia == null || referencia.getId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A quadra deve ser informada.");
        }
        Quadra quadra = quadras.findById(referencia.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Quadra não encontrada."));
        if (quadra.getArena() == null || quadra.getArena().getAdministrador() == null
                || !usuario.getId().equals(quadra.getArena().getAdministrador().getId())) {
            throw new AccessDeniedException("Você não tem permissão para gerenciar tarifas desta quadra.");
        }
        return quadra;
    }

    private Map<String, Object> dadosTarifa(Tarifa tarifa) {
        var quadra = tarifa.getQuadra();
        return RegistroLog.tarifa(tarifa, quadra == null || quadra.getId() == null
                ? null : quadras.findById(quadra.getId()).orElse(null));
    }

    private void registrarLog(Tarifa tarifa, Usuario usuario, String acao, String descricao,
            Map<String, Object> antes) {
        LogTarifa log = new LogTarifa();
        log.setAcao(acao);
        log.setDataHora(HorarioLocaSport.agoraUtc());
        log.setUsuario(usuario);
        log.setTarifa(tarifa);
        var detalhes = dadosTarifa(tarifa);
        if (!antes.isEmpty()) detalhes.put("alteracoes", RegistroLog.alteracoes(antes, detalhes));
        RegistroLog.preencher(log, RegistroLog.autor(usuario), descricao, RegistroLog.estado(antes),
                RegistroLog.estado(detalhes), "Sucesso", detalhes);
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
