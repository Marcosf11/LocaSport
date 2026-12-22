
package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.model.BloqueioQuadra;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.UsuarioRepository;
import com.locasport.LocaSport.Service.BloqueioQuadraService;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import com.locasport.LocaSport.model.Quadra;
import com.locasport.LocaSport.Service.BloqueioQuadraService.Afetada;
import com.locasport.LocaSport.Service.BloqueioQuadraService.ConfirmacaoNecessaria;
import com.locasport.LocaSport.Service.BloqueioQuadraService.BloqueioInvalido;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/bloqueios")
public class BloqueioQuadraController {

    private final BloqueioQuadraService bloqueioService;
    private final UsuarioRepository usuarioRepository;

    public BloqueioQuadraController(
            BloqueioQuadraService bloqueioService,
            UsuarioRepository usuarioRepository) {

        this.bloqueioService = bloqueioService;
        this.usuarioRepository = usuarioRepository;
    }

    public record QuadraRef(Long id) {}
    public record Pedido(QuadraRef quadra, LocalDate data, LocalTime horaInicio, LocalTime horaFim,
                         String motivo, Boolean confirmarCancelamento, List<Afetada> reservas) {
        BloqueioQuadra entidade() {
            var alvo = new Quadra();
            alvo.setId(quadra == null ? null : quadra.id());
            var bloqueio = new BloqueioQuadra();
            bloqueio.setQuadra(alvo);
            bloqueio.setData(data);
            bloqueio.setHoraInicio(horaInicio);
            bloqueio.setHoraFim(horaFim);
            bloqueio.setMotivo(motivo);
            return bloqueio;
        }
    }

    public record Impacto(List<Afetada> reservas) {}

    @ExceptionHandler(ConfirmacaoNecessaria.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    Impacto confirmar(ConfirmacaoNecessaria erro) {
        return new Impacto(erro.reservas);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BloqueioQuadraService.Resultado criar(
            @RequestBody Pedido pedido,
            @AuthenticationPrincipal Jwt jwt) {

        Usuario usuario = buscarUsuarioAutenticado(jwt);

        try {
            return bloqueioService.salvar(pedido.entidade(), usuario,
                    Boolean.TRUE.equals(pedido.confirmarCancelamento()) ? pedido.reservas() : null);
        } catch (BloqueioInvalido | ConfirmacaoNecessaria e) {
            throw e;
        } catch (IllegalArgumentException e) {
            throw tratarErro(e);
        }
    }

    @ExceptionHandler(BloqueioInvalido.class)
    ProblemDetail bloqueioInvalido(BloqueioInvalido erro) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, erro.getMessage());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail formatoInvalido() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "Confira a quadra, a data e os horários informados.");
    }

    @GetMapping("/quadra/{quadraId}")
    public List<BloqueioQuadra> listarPorQuadra(
            @PathVariable Long quadraId,
            @AuthenticationPrincipal Jwt jwt) {

        Usuario usuario = buscarUsuarioAutenticado(jwt);

        try {
            return bloqueioService.listarPorQuadra(
                    quadraId, usuario);
        } catch (IllegalArgumentException e) {
            throw tratarErro(e);
        }
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {

        Usuario usuario = buscarUsuarioAutenticado(jwt);

        try {
            bloqueioService.excluir(id, usuario);
        } catch (IllegalArgumentException e) {
            throw tratarErro(e);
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

    private ResponseStatusException tratarErro(
            IllegalArgumentException e) {

        String mensagem = e.getMessage();

        if (mensagem != null
                && (mensagem.startsWith("Somente administradores")
                || mensagem.startsWith("Você não tem permissão"))) {

            return new ResponseStatusException(
                    HttpStatus.FORBIDDEN, mensagem);
        }

        return new ResponseStatusException(
                HttpStatus.BAD_REQUEST, mensagem);
    }
}
