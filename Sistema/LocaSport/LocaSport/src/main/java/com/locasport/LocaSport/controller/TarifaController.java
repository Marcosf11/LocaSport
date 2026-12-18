
package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.Service.TarifaService;
import com.locasport.LocaSport.model.DiaSemana;
import com.locasport.LocaSport.dto.TarifaRequest;
import com.locasport.LocaSport.dto.TarifaResponse;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.UsuarioRepository;

import java.time.LocalTime;
import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/tarifas")
public class TarifaController {

    private final TarifaService tarifaService;
    private final UsuarioRepository usuarioRepository;

    public TarifaController(
            TarifaService tarifaService,
            UsuarioRepository usuarioRepository) {
        this.tarifaService = tarifaService;
        this.usuarioRepository = usuarioRepository;
    }

    @PostMapping({"", "/usuario/{usuarioId}"})
    @ResponseStatus(HttpStatus.CREATED)
    public TarifaResponse salvar(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody TarifaRequest tarifa) {

        Usuario usuario = responsavel(jwt);

        return TarifaResponse.de(tarifaService.salvar(tarifa.paraTarifa(), usuario));
    }

    @PutMapping({"/{id}", "/{id}/usuario/{usuarioId}"})
    public TarifaResponse atualizar(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody TarifaRequest tarifa) {

        Usuario usuario = responsavel(jwt);

        return TarifaResponse.de(tarifaService.atualizar(id, tarifa.paraTarifa(), usuario));
    }

    @DeleteMapping({"/{id}", "/{id}/usuario/{usuarioId}"})
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        Usuario usuario = responsavel(jwt);

        tarifaService.excluir(id, usuario);
    }

    private Usuario responsavel(Jwt jwt) {
        if (jwt == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return usuarioRepository.findById(Long.valueOf(jwt.getSubject()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    @GetMapping("/quadra/{quadraId}")
    public List<TarifaResponse> listarPorQuadra(@PathVariable Long quadraId, @AuthenticationPrincipal Jwt jwt) {
        tarifaService.validarConsulta(quadraId, responsavel(jwt));
        return tarifaService.listarPorQuadra(quadraId).stream()
                .map(TarifaResponse::de).toList();
    }

    @GetMapping("/quadra/{quadraId}/dia/{Dia_semana}")
    public List<TarifaResponse> listarPorQuadraEDia(
            @PathVariable("quadraId") Long quadraId,
            @PathVariable("Dia_semana") DiaSemana diaSemana, @AuthenticationPrincipal Jwt jwt) {
        tarifaService.validarConsulta(quadraId, responsavel(jwt));
        return tarifaService.listarPorQuadraEDia(quadraId, diaSemana).stream()
                .map(TarifaResponse::de).toList();
    }

    @GetMapping("/quadra/{quadraId}/horarios")
    public List<LocalTime> listarHorariosDeInicio(@PathVariable Long quadraId, @RequestParam DiaSemana diaSemana,
            @RequestParam @Positive @Max(23) int duracaoHoras, @AuthenticationPrincipal Jwt jwt) {
        tarifaService.validarConsulta(quadraId, responsavel(jwt));
        return tarifaService.listarHorariosDeInicio(
                quadraId,
                diaSemana,
                duracaoHoras);
    }
}
