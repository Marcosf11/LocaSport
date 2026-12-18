
package com.locasport.LocaSport.controller;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import com.locasport.LocaSport.Service.ReservaService;
import com.locasport.LocaSport.Service.CancelamentoService;
import com.locasport.LocaSport.Service.AgendaPainelService;
import com.locasport.LocaSport.dto.AgendaPainelResponse;
import com.locasport.LocaSport.dto.ReservaPainelResponse;
import com.locasport.LocaSport.dto.ReservasPorDiaResponse;
import com.locasport.LocaSport.dto.ReservaRequest;
import com.locasport.LocaSport.dto.ReservaResponse;
import com.locasport.LocaSport.dto.ProximaReservaResponse;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.UsuarioRepository;

import org.springframework.format.annotation.DateTimeFormat;
import jakarta.validation.Valid;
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
    @ResponseStatus(HttpStatus.CREATED)
    public ReservaResponse criar(
            @Valid @RequestBody ReservaRequest reserva,
            @RequestParam(required = false) java.math.BigDecimal taxaEsperada,
            @AuthenticationPrincipal Jwt jwt) {

        Usuario usuario = buscarUsuarioAutenticado(jwt);

        return ReservaResponse.de(reservaService.criar(reserva.paraReserva(), usuario, taxaEsperada));
    }

    @GetMapping("/{reservaId}/previa-cancelamento")
    public CancelamentoService.Previa previa(@PathVariable Long reservaId, @AuthenticationPrincipal Jwt jwt) {
        return cancelamentos.previa(reservaId, buscarUsuarioAutenticado(jwt));
    }

    @PostMapping("/{reservaId}/cancelamento")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancelar(@PathVariable Long reservaId, @Valid @RequestBody CancelamentoService.Confirmacao confirmacao,
            @AuthenticationPrincipal Jwt jwt) {
        cancelamentos.cancelar(reservaId, buscarUsuarioAutenticado(jwt), confirmacao);
    }

    // Compatibilidade com APKs que ainda enviam a confirmação no DELETE.
    @Deprecated
    @DeleteMapping("/{reservaId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancelarLegado(@PathVariable Long reservaId,
            @Valid @RequestBody CancelamentoService.Confirmacao confirmacao, @AuthenticationPrincipal Jwt jwt) {
        cancelar(reservaId, confirmacao, jwt);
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

        return reservaService.listarHorariosDisponiveis(quadraId, data, duracaoHoras);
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

    @GetMapping("/dashboard/semana/por-dia")
    public List<ReservasPorDiaResponse> contarReservasPorDiaNaSemana(
            @AuthenticationPrincipal Jwt jwt) {

        Usuario usuario = administrador(jwt);

        return reservaService.contarReservasPorDiaNaSemana(
                usuario.getId());
    }

    @JsonFormat(shape = JsonFormat.Shape.ARRAY)
    @JsonPropertyOrder({"data", "quantidade"})
    public record DiaLegado(LocalDate data, long quantidade) {}

    @Deprecated
    @GetMapping("/dashboard/semana")
    public List<DiaLegado> semanaLegada(@AuthenticationPrincipal Jwt jwt) {
        return contarReservasPorDiaNaSemana(jwt).stream()
                .map(dia -> new DiaLegado(dia.data(), dia.quantidade()))
                .toList();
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

    private static org.springframework.data.domain.PageRequest paginar(int pagina, int tamanho) {
        if (pagina < 0 || tamanho < 1 || tamanho > 100 || (long) pagina * tamanho > Integer.MAX_VALUE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Paginação inválida.");
        }
        return org.springframework.data.domain.PageRequest.of(pagina, tamanho);
    }

    @GetMapping("/painel")
    public List<ReservaPainelResponse> listarNoPeriodo(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fim,
            @RequestParam(required = false) Long quadraId,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "25") int tamanho,
            @AuthenticationPrincipal Jwt jwt) {
        Usuario usuario = buscarUsuarioAutenticado(jwt);
        if (!"Administrador".equalsIgnoreCase(usuario.getPerfil())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        if (fim.isBefore(inicio) || fim.toEpochDay() - inicio.toEpochDay() >= 366) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selecione um período de até 366 dias.");
        }
        return reservaService.listarNoPeriodo(usuario.getId(), inicio, fim, quadraId, paginar(pagina, tamanho));
    }

    @org.springframework.beans.factory.annotation.Value("${locasport.exportacao.limite:1000}")
    private int limiteExportacao = 1000;

    @GetMapping("/dashboard/proximas")
    public List<ProximaReservaResponse> buscarProximasReservas(
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "25") int tamanho,
            @RequestParam(defaultValue = "false") boolean exportar,
            @AuthenticationPrincipal Jwt jwt) {

        Usuario usuario = administrador(jwt);

        var pedido = exportar ? org.springframework.data.domain.PageRequest.of(0, limiteExportacao + 1) : paginar(pagina, tamanho);
        var reservas = reservaService.buscarProximasReservas(usuario.getId(), pedido);
        if (exportar && reservas.size() > limiteExportacao) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "O CSV excede o limite de reservas. Use PDF ou Excel com filtros.");
        }
        return reservas;
    }
}
