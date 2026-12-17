package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.dto.IntervaloHorario;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import com.locasport.LocaSport.model.DiaSemana;
import com.locasport.LocaSport.model.Disponibilidade;
import com.locasport.LocaSport.model.Quadra;
import com.locasport.LocaSport.model.Tarifa;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.DisponibilidadeRepository;
import com.locasport.LocaSport.repository.QuadraRepository;
import com.locasport.LocaSport.repository.TarifaRepository;
import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class FaixaQuadraService {
    public record Faixa(@NotNull DiaSemana diaSemana, @NotNull LocalTime inicio,
            @NotNull LocalTime fim, @NotNull @Positive BigDecimal valor) implements IntervaloHorario {}

    private final DisponibilidadeService disponibilidades;
    private final TarifaService tarifas;
    private final QuadraRepository quadras;
    private final DisponibilidadeRepository horarios;
    private final TarifaRepository precos;

    public FaixaQuadraService(DisponibilidadeService disponibilidades, TarifaService tarifas,
            QuadraRepository quadras, DisponibilidadeRepository horarios, TarifaRepository precos) {
        this.disponibilidades = disponibilidades;
        this.tarifas = tarifas;
        this.quadras = quadras;
        this.horarios = horarios;
        this.precos = precos;
    }

    public void criar(Long quadraId, List<Faixa> faixas, Usuario usuario) {
        Quadra quadra = bloquearQuadraPropria(quadraId, usuario);
        if (faixas == null || faixas.isEmpty() || faixas.stream().anyMatch(Objects::isNull)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe as faixas de horário e preço.");
        }
        for (Faixa faixa : faixas) {
            tarifas.salvar(tarifa(quadra, faixa), usuario);
            if (horarios.existsByQuadraIdAndDiaSemanaIgnoreCaseAndHoraInicioAndHoraFimAndFlAtivoTrue(
                    quadraId, faixa.diaSemana().name(), faixa.inicio(), faixa.fim())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Já existe uma disponibilidade para esta faixa.");
            }
            disponibilidades.salvar(disponibilidade(quadra, faixa), usuario);
        }
    }

    public void atualizar(Long quadraId, Long id, Faixa faixa, Usuario usuario) {
        Quadra quadra = bloquearQuadraPropria(quadraId, usuario);
        Disponibilidade horario = horarioAtivo(quadraId, id);
        Tarifa anterior = tarifaCorrespondente(horario, quadraId);
        if (anterior == null) {
            tarifas.salvar(tarifa(quadra, faixa), usuario);
        } else {
            tarifas.atualizar(anterior.getId(), tarifa(quadra, faixa), usuario);
        }
        if (horarios.existsByQuadraIdAndDiaSemanaIgnoreCaseAndHoraInicioAndHoraFimAndFlAtivoTrueAndIdNot(
                quadraId, faixa.diaSemana().name(), faixa.inicio(), faixa.fim(), id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Já existe uma disponibilidade para esta faixa.");
        }
        disponibilidades.atualizar(id, disponibilidade(quadra, faixa), usuario);
    }

    public void excluir(Long quadraId, Long id, Usuario usuario) {
        bloquearQuadraPropria(quadraId, usuario);
        Disponibilidade horario = horarioAtivo(quadraId, id);
        Tarifa anterior = tarifaCorrespondente(horario, quadraId);
        if (anterior != null) {
            tarifas.excluir(anterior.getId(), usuario);
        }
        disponibilidades.excluir(id, usuario);
    }

    private Quadra bloquearQuadraPropria(Long id, Usuario usuario) {
        if (usuario == null || usuario.getId() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        if (!"Administrador".equalsIgnoreCase(usuario.getPerfil())) {
            throw new AccessDeniedException("Somente administradores podem gerenciar faixas.");
        }
        Quadra quadra = quadras.buscarPorIdComBloqueio(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Quadra não encontrada."));
        if (quadra.getArena() == null || quadra.getArena().getAdministrador() == null
                || !usuario.getId().equals(quadra.getArena().getAdministrador().getId())) {
            throw new AccessDeniedException("Você não tem permissão para gerenciar faixas desta quadra.");
        }
        return quadra;
    }

    private Disponibilidade horarioAtivo(Long quadraId, Long id) {
        return horarios.findById(id)
                .filter(horario -> horario.getQuadra() != null && quadraId.equals(horario.getQuadra().getId())
                        && horario.isFlAtivo())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Disponibilidade ativa não encontrada nesta quadra."));
    }

    private Tarifa tarifaCorrespondente(Disponibilidade horario, Long quadraId) {
        var correspondentes = precos.findByQuadraIdAndFlAtivoTrue(quadraId).stream()
                .filter(preco -> preco.getDiaSemana() != null
                        && preco.getDiaSemana().name().equalsIgnoreCase(horario.getDiaSemana())
                        && Objects.equals(preco.getHora_Inicio(), horario.getHoraInicio())
                        && Objects.equals(preco.getHoraFim(), horario.getHoraFim()))
                .limit(2).toList();
        if (correspondentes.isEmpty()) {
            return null;
        }
        if (correspondentes.size() > 1
                || horarios.existsByQuadraIdAndDiaSemanaIgnoreCaseAndHoraInicioAndHoraFimAndFlAtivoTrueAndIdNot(
                        quadraId, horario.getDiaSemana(), horario.getHoraInicio(), horario.getHoraFim(), horario.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Há mais de um horário ou tarifa para esta faixa. Revise os registros existentes.");
        }
        return correspondentes.getFirst();
    }

    private Tarifa tarifa(Quadra quadra, Faixa faixa) {
        var tarifa = new Tarifa();
        tarifa.setQuadra(quadra);
        tarifa.setDiaSemana(faixa.diaSemana());
        tarifa.setHora_Inicio(faixa.inicio());
        tarifa.setHoraFim(faixa.fim());
        tarifa.setValor(faixa.valor());
        return tarifa;
    }

    private Disponibilidade disponibilidade(Quadra quadra, Faixa faixa) {
        var horario = new Disponibilidade();
        horario.setQuadra(quadra);
        horario.setDiaSemana(faixa.diaSemana().name());
        horario.setHoraInicio(faixa.inicio());
        horario.setHoraFim(faixa.fim());
        horario.setDisponivel(true);
        return horario;
    }
}
