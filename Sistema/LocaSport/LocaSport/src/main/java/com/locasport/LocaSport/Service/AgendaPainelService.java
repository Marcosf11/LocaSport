package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.config.HorarioLocaSport;
import com.locasport.LocaSport.dto.AgendaPainelResponse;
import com.locasport.LocaSport.dto.AgendaPainelResponse.Dia;
import com.locasport.LocaSport.dto.AgendaPainelResponse.Evento;
import com.locasport.LocaSport.model.Quadra;
import com.locasport.LocaSport.repository.BloqueioQuadraRepository;
import com.locasport.LocaSport.repository.QuadraRepository;
import com.locasport.LocaSport.repository.ReservaRepository;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AgendaPainelService {
    private static final Set<String> STATUS_RESERVADOS = Set.of("pendente", "confirmada", "ativo");

    private final QuadraRepository quadras;
    private final ReservaRepository reservas;
    private final BloqueioQuadraRepository bloqueios;
    private final ReservaService reservaService;

    public AgendaPainelService(QuadraRepository quadras, ReservaRepository reservas,
            BloqueioQuadraRepository bloqueios, ReservaService reservaService) {
        this.quadras = quadras;
        this.reservas = reservas;
        this.bloqueios = bloqueios;
        this.reservaService = reservaService;
    }

    @Transactional(readOnly = true)
    public AgendaPainelResponse consultar(Long administradorId, LocalDate inicio, Long quadraId) {
        List<Quadra> gerenciadas = quadras.listarParaAgenda(administradorId);
        if (gerenciadas.isEmpty() && quadraId == null) {
            return new AgendaPainelResponse(List.of(), null, List.of());
        }

        Quadra quadra = gerenciadas.stream().filter(item -> quadraId == null || quadraId.equals(item.getId()))
                .findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Quadra indisponível na agenda."));
        var opcoes = gerenciadas.stream().map(item -> new AgendaPainelResponse.QuadraOpcao(
                item.getId(), item.getDescricao(), item.getArena().getId(), item.getArena().getNome())).toList();

        LocalDate fim = inicio.plusDays(6);
        Map<LocalDate, List<Evento>> eventosPorDia = new HashMap<>();

        reservas.listarNoPeriodo(administradorId, inicio, fim, quadra.getId(), org.springframework.data.domain.Pageable.unpaged()).stream()
                .filter(item -> item.status() != null && (STATUS_RESERVADOS.contains(item.status().toLowerCase(Locale.ROOT))
                        || "Cancelada".equalsIgnoreCase(item.status())))
                .forEach(item -> eventosPorDia.computeIfAbsent(item.data(), data -> new ArrayList<>())
                        .add(new Evento("Cancelada".equalsIgnoreCase(item.status()) ? "cancelado" : "reservado",
                                item.inicio(), item.fim(), item.cliente(), item.status(), item.id())));

        bloqueios.findByQuadraIdAndFlAtivoTrueAndDataBetween(quadra.getId(), inicio, fim)
                .forEach(item -> eventosPorDia.computeIfAbsent(item.getData(), data -> new ArrayList<>())
                        .add(new Evento("bloqueado", item.getHoraInicio(), item.getHoraFim(), item.getMotivo(), null)));

        boolean aceitaReservas = quadra.getStatus() != null && "Ativa".equalsIgnoreCase(quadra.getStatus().getDescricao())
                && quadra.getArena().getStatus() != null && "Ativa".equalsIgnoreCase(quadra.getArena().getStatus().getDescricao());
        LocalDate hoje = HorarioLocaSport.hoje();
        List<Dia> dias = inicio.datesUntil(fim.plusDays(1)).map(data -> {
            List<Evento> eventos = eventosPorDia.computeIfAbsent(data, chave -> new ArrayList<>());
            if (aceitaReservas && !data.isBefore(hoje)) {
                reservaService.listarHorariosDisponiveis(quadra.getId(), data, 1).forEach(hora ->
                        eventos.add(new Evento("livre", hora, hora.plusHours(1), null, null)));
            }
            eventos.sort(Comparator.comparing(Evento::inicio, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(Evento::tipo));
            return new Dia(data, eventos);
        }).toList();
        return new AgendaPainelResponse(opcoes, quadra.getId(), dias);
    }
}
