
package com.locasport.LocaSport.controller;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import com.locasport.LocaSport.Service.ReservaService;
import com.locasport.LocaSport.Service.CancelamentoService;
import com.locasport.LocaSport.Service.AgendaPainelService;
import com.locasport.LocaSport.dto.AgendaPainelResponse;
import com.locasport.LocaSport.dto.ReservaPainelResponse;
import com.locasport.LocaSport.model.Reserva;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.UsuarioRepository;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/reservas")
public class ReservaController {

    private final ReservaService reservaService;
    private final UsuarioRepository usuarioRepository;
    private final AgendaPainelService agendaPainelService;

    private final CancelamentoService cancelamentos;

    public ReservaController(
            ReservaService reservaService,
            UsuarioRepository usuarioRepository,
            AgendaPainelService agendaPainelService, CancelamentoService cancelamentos) {

        this.reservaService = reservaService;
        this.usuarioRepository = usuarioRepository;
        this.agendaPainelService = agendaPainelService;
        this.cancelamentos = cancelamentos;
    }

    @PostMapping
    public Reserva criar(
            @RequestBody Reserva reserva,
            @AuthenticationPrincipal Jwt jwt) {

        Usuario usuario = buscarUsuarioAutenticado(jwt);

        try {
            return reservaService.salvar(reserva, usuario);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    e.getMessage());
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Não foi possível criar a reserva.");
        }
    }

    @GetMapping("/{reservaId}/previa-cancelamento")
    public CancelamentoService.Previa previa(@PathVariable Long reservaId, @AuthenticationPrincipal Jwt jwt) {
        return cancelamentos.previa(reservaId, buscarUsuarioAutenticado(jwt));
    }

    @DeleteMapping("/{reservaId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancelar(@PathVariable Long reservaId, @RequestBody CancelamentoService.Confirmacao confirmacao,
            @AuthenticationPrincipal Jwt jwt) {
        cancelamentos.cancelar(reservaId, buscarUsuarioAutenticado(jwt), confirmacao);
    }

    @GetMapping("/horarios-disponiveis")
    public List<LocalTime> listarHorariosDisponiveis(
            @RequestParam Long quadraId,
            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate data,
            @RequestParam(defaultValue = "1") int duracaoHoras,
            @AuthenticationPrincipal Jwt jwt) {

        buscarUsuarioAutenticado(jwt);

        try {
            return reservaService.listarHorariosDisponiveis(
                    quadraId,
                    data,
                    duracaoHoras);

        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    e.getMessage());
        }
    }

    private Usuario buscarUsuarioAutenticado(Jwt jwt) {

        if (jwt == null || jwt.getSubject() == null) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Usuário não autenticado.");
        }

        final Long usuarioId;

        try {
            usuarioId = Long.valueOf(jwt.getSubject());
        } catch (NumberFormatException e) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Token de autenticação inválido.");
        }

        return usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Usuário autenticado não encontrado."));
    }

    private Usuario administrador(Jwt jwt) {
        Usuario usuario = buscarUsuarioAutenticado(jwt);
        if (!"Administrador".equalsIgnoreCase(usuario.getPerfil())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return usuario;
    }

    @GetMapping("/dashboard/hoje")
    public long contarReservasHoje(
            @AuthenticationPrincipal Jwt jwt) {

        Usuario usuario = administrador(jwt);

        return reservaService.contarReservasHojePorAdministrador(
                usuario.getId());
    }

    @GetMapping("/dashboard/pendentes")
    public long contarReservasPendentes(
            @AuthenticationPrincipal Jwt jwt) {

        Usuario usuario = administrador(jwt);

        return reservaService.contarReservasPendentesPorAdministrador(
                usuario.getId());
    }

    @GetMapping("/dashboard/semana")
    public List<Object[]> contarReservasPorDiaNaSemana(
            @AuthenticationPrincipal Jwt jwt) {

        Usuario usuario = administrador(jwt);

        return reservaService.contarReservasPorDiaNaSemana(
                usuario.getId());
    }

    @GetMapping("/painel/agenda")
    public AgendaPainelResponse consultarAgenda(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
            @RequestParam(required = false) Long quadraId,
            @AuthenticationPrincipal Jwt jwt) {
        Usuario usuario = buscarUsuarioAutenticado(jwt);
        if (!"Administrador".equalsIgnoreCase(usuario.getPerfil())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        if (inicio.isAfter(LocalDate.MAX.minusDays(7))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe uma semana válida.");
        }
        return agendaPainelService.consultar(usuario.getId(), inicio, quadraId);
    }

    @GetMapping("/painel")
    public List<ReservaPainelResponse> listarNoPeriodo(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fim,
            @AuthenticationPrincipal Jwt jwt) {
        Usuario usuario = buscarUsuarioAutenticado(jwt);
        if (!"Administrador".equalsIgnoreCase(usuario.getPerfil())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        if (fim.isBefore(inicio) || fim.toEpochDay() - inicio.toEpochDay() >= 366) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selecione um período de até 366 dias.");
        }
        return reservaService.listarNoPeriodo(usuario.getId(), inicio, fim);
    }

    @GetMapping("/dashboard/proximas")
    public List<Reserva> buscarProximasReservas(
            @AuthenticationPrincipal Jwt jwt) {

        Usuario usuario = administrador(jwt);

        return reservaService.buscarProximasReservas(
                usuario.getId());
    }
}
