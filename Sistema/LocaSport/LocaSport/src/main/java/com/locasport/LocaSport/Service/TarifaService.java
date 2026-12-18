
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
import java.util.TreeSet;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalTime;
import java.time.Duration;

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

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Tarifa salvar(Tarifa tarifa, Usuario usuario) {
        validarAdministrador(usuario);
        validarDados(tarifa);
        Quadra quadra = bloquearQuadraDoAdministrador(quadraInformada(tarifa), usuario);
        validarConflito(tarifa, quadra.getId(), null, tarifa.isFlAtivo());

        tarifa.setId(null);
        tarifa.setQuadra(quadra);
        Tarifa tarifaSalva = tarifaRepository.save(tarifa);

        registrarLog(tarifaSalva, usuario, "Criacao", "Tarifa criada.", Map.of());

        return tarifaSalva;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Tarifa atualizar(Long id, Tarifa dadosAtualizados, Usuario usuario) {
        validarAdministrador(usuario);
        validarDados(dadosAtualizados);
        Long origemId = buscarQuadraId(id);
        Long destinoId = quadraInformada(dadosAtualizados);
        Quadra primeira = bloquearQuadraDoAdministrador(Math.min(origemId, destinoId), usuario);
        Quadra destino = primeira;
        if (!origemId.equals(destinoId)) {
            Quadra segunda = bloquearQuadraDoAdministrador(Math.max(origemId, destinoId), usuario);
            destino = destinoId.equals(primeira.getId()) ? primeira : segunda;
        }
        Tarifa tarifaExistente = relerNaQuadra(id, origemId);
        validarConflito(dadosAtualizados, destinoId, id, tarifaExistente.isFlAtivo());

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

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void excluir(Long id, Usuario usuario) {
        validarAdministrador(usuario);
        Long origemId = buscarQuadraId(id);
        bloquearQuadraDoAdministrador(origemId, usuario);
        Tarifa tarifa = relerNaQuadra(id, origemId);

        if (!tarifa.isFlAtivo()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Tarifa já está inativa.");
        }

        var antes = dadosTarifa(tarifa);
        tarifa.setFlAtivo(false);
        tarifaRepository.save(tarifa);

        registrarLog(tarifa, usuario, "Exclusao", "Tarifa desativada.", antes);
    }

    public void validarConsulta(Long id, Usuario usuario) {
        if ("Cliente".equalsIgnoreCase(usuario.getPerfil())) return;
        validarAdministrador(usuario);
        var quadra = quadras.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!Autorizacao.gerencia(usuario, quadra.getArena())) throw new AccessDeniedException("Quadra não vinculada.");
    }

    private void validarAdministrador(Usuario usuario) {
        if (usuario == null || usuario.getId() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        if (!Autorizacao.painel(usuario)) {
            throw new AccessDeniedException("Somente administradores podem gerenciar tarifas.");
        }
    }

    private Long buscarQuadraId(Long id) {
        return tarifaRepository.buscarQuadraId(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tarifa não encontrada."));
    }

    private Tarifa relerNaQuadra(Long id, Long origemId) {
        Tarifa tarifa = tarifaRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tarifa não encontrada."));
        if (tarifa.getQuadra() == null || !origemId.equals(tarifa.getQuadra().getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A quadra da tarifa mudou. Atualize os dados e tente novamente.");
        }
        return tarifa;
    }

    private Long quadraInformada(Tarifa tarifa) {
        if (tarifa.getQuadra() == null || tarifa.getQuadra().getId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A quadra deve ser informada.");
        }
        return tarifa.getQuadra().getId();
    }

    private Quadra bloquearQuadraDoAdministrador(Long id, Usuario usuario) {
        Quadra quadra = quadras.buscarPorIdComBloqueio(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Quadra não encontrada."));
        if (!Autorizacao.gerencia(usuario, quadra.getArena())) {
            throw new AccessDeniedException("Você não tem permissão para gerenciar tarifas desta quadra.");
        }
        return quadra;
    }

    private void validarDados(Tarifa tarifa) {
        if (tarifa == null || tarifa.getValor() == null || tarifa.getValor().signum() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "O valor por hora deve ser maior que zero.");
        }
        if (!CapacidadeMonetaria.cabeEmDecimalDeCentavos(tarifa.getValor(), 38)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Informe um valor por hora válido em centavos.");
        }
        if (tarifa.getDiaSemana() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe o dia da semana da tarifa.");
        }
        if (tarifa.getHora_Inicio() == null || tarifa.getHoraFim() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe os horários inicial e final da tarifa.");
        }
        if (!tarifa.getHoraFim().isAfter(tarifa.getHora_Inicio())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "O horário final deve ser posterior ao inicial.");
        }
        if (tarifa.getHora_Inicio().getNano() != 0 || tarifa.getHoraFim().getNano() != 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe horários sem frações de segundo.");
        }
    }

    private void validarConflito(Tarifa tarifa, Long quadraId, Long idIgnorado, boolean ativa) {
        if (ativa && tarifaRepository.existeSobreposicao(quadraId, tarifa.getDiaSemana(),
                tarifa.getHora_Inicio(), tarifa.getHoraFim(), idIgnorado)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Já existe uma tarifa ativa que coincide com este período.");
        }
    }

    static boolean utilizavel(Tarifa tarifa) {
        return tarifa.isFlAtivo() && tarifa.getDiaSemana() != null
                && tarifa.getHora_Inicio() != null && tarifa.getHoraFim() != null
                && tarifa.getHoraFim().isAfter(tarifa.getHora_Inicio())
                && tarifa.getValor() != null && tarifa.getValor().signum() > 0
                && CapacidadeMonetaria.cabeEmDecimalDeCentavos(tarifa.getValor(), 38);
    }

    static boolean cobrePeriodo(Tarifa tarifa, LocalTime inicio, LocalTime fim) {
        return !inicio.isBefore(tarifa.getHora_Inicio()) && !fim.isAfter(tarifa.getHoraFim());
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
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A duração deve ser maior que zero.");
        }

        if (duracaoHoras >= 24) {
            return List.of();
        }
        long duracao = Duration.ofHours(duracaoHoras).toNanos();
        long passo = Duration.ofHours(1).toNanos();
        var horarios = new TreeSet<LocalTime>();
        var tarifasValidas = listarPorQuadraEDia(quadraId, diaSemana).stream()
                .filter(TarifaService::utilizavel).toList();
        for (Tarifa tarifa : tarifasValidas) {
            long ultimoInicio = tarifa.getHoraFim().toNanoOfDay() - duracao;
            for (long inicio = tarifa.getHora_Inicio().toNanoOfDay(); inicio <= ultimoInicio; inicio += passo) {
                horarios.add(LocalTime.ofNanoOfDay(inicio));
            }
        }
        horarios.removeIf(inicio -> {
            var fim = LocalTime.ofNanoOfDay(inicio.toNanoOfDay() + duracao);
            return tarifasValidas.stream().filter(tarifa -> cobrePeriodo(tarifa, inicio, fim))
                    .limit(2).count() > 1;
        });
        return List.copyOf(horarios);

    }
}
