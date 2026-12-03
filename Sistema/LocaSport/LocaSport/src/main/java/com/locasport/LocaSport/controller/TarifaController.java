
package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.Service.TarifaService;
import com.locasport.LocaSport.model.DiaSemana;
import com.locasport.LocaSport.model.Tarifa;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.UsuarioRepository;

import java.time.LocalTime;
import java.util.List;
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

    @PostMapping("/usuario/{usuarioId}")
    @ResponseStatus(HttpStatus.CREATED)
    public Tarifa salvar(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody Tarifa tarifa) {

        Usuario usuario = responsavel(jwt);

        return tarifaService.salvar(tarifa, usuario);
    }

    @PutMapping("/{id}/usuario/{usuarioId}")
    public Tarifa atualizar(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt, @RequestBody Tarifa tarifa) {

        Usuario usuario = responsavel(jwt);

        return tarifaService.atualizar(id, tarifa, usuario);
    }

    @DeleteMapping("/{id}/usuario/{usuarioId}")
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
    public List<Tarifa> listarPorQuadra(@PathVariable Long quadraId) {
        return tarifaService.listarPorQuadra(quadraId);
    }

    @GetMapping("/quadra/{quadraId}/dia/{Dia_semana}")
    public List<Tarifa> listarPorQuadraEDia(
            @PathVariable("quadraId") Long quadraId,
            @PathVariable("Dia_semana") DiaSemana diaSemana) {
        return tarifaService.listarPorQuadraEDia(quadraId, diaSemana);
    }

    @GetMapping("/quadra/{quadraId}/horarios")
    public List<LocalTime> listarHorariosDeInicio(@PathVariable Long quadraId, @RequestParam DiaSemana diaSemana,
            @RequestParam int duracaoHoras) {
        return tarifaService.listarHorariosDeInicio(
                quadraId,
                diaSemana,
                duracaoHoras);
    }
}
