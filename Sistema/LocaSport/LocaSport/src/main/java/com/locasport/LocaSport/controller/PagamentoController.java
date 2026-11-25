
package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.Service.OrcamentoPagamentoService;
import com.locasport.LocaSport.Service.PagamentoService;
import com.locasport.LocaSport.model.Pagamento;
import com.locasport.LocaSport.model.Reserva;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.PagamentoRepository;
import com.locasport.LocaSport.repository.UsuarioRepository;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

@RestController
@RequestMapping("/api/pagamentos")
public class PagamentoController {

    private final PagamentoService pagamentoService;
    private final OrcamentoPagamentoService orcamentoPagamentoService;
    private final UsuarioRepository usuarioRepository;
    private final PagamentoRepository pagamentoRepository;

    public PagamentoController(
            PagamentoService pagamentoService,
            OrcamentoPagamentoService orcamentoPagamentoService,
            UsuarioRepository usuarioRepository,
            PagamentoRepository pagamentoRepository) {

        this.pagamentoService = pagamentoService;
        this.orcamentoPagamentoService = orcamentoPagamentoService;
        this.usuarioRepository = usuarioRepository;
        this.pagamentoRepository = pagamentoRepository;
    }

    @PostMapping("/orcamento")
    public Map<String, Object> calcularOrcamento(
            @RequestBody Reserva reserva,
            @AuthenticationPrincipal Jwt jwt) {

        Usuario usuario = buscarUsuarioAutenticado(jwt);

        try {
            return orcamentoPagamentoService.calcular(
                    reserva,
                    usuario
            );

        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    e.getMessage());
        }
    }

    @PostMapping
    public Pagamento criar(
            @RequestBody Pagamento pagamento,
            @AuthenticationPrincipal Jwt jwt) {

        Usuario usuario = buscarUsuarioAutenticado(jwt);

        try {
            return pagamentoService.salvar(pagamento, usuario);

        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    e.getMessage());

        } catch (RestClientException e) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "Não foi possível criar o pagamento Pix no Mercado Pago.",
                    e);
        }
    }

    @PostMapping("/{pagamentoId}/simular")
    public Pagamento simular(
            @PathVariable Long pagamentoId,
            @RequestParam boolean aprovado,
            @AuthenticationPrincipal Jwt jwt) {

        Usuario usuario = buscarUsuarioAutenticado(jwt);

        try {
            return pagamentoService.simularResultado(
                    pagamentoId, usuario, aprovado);

        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    e.getMessage());
        }
    }

    @PostMapping("/mercado-pago/{orderId}/processar")
    public Pagamento processarOrderMercadoPago(
            @PathVariable String orderId,
            @AuthenticationPrincipal Jwt jwt) {

        Usuario usuario = buscarUsuarioAutenticado(jwt);

        Pagamento pagamento = pagamentoRepository
                .findByMercadoPagoOrderId(orderId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Pagamento não encontrado."));

        if (pagamento.getReserva() == null
                || pagamento.getReserva().getUsuario() == null
                || !pagamento.getReserva().getUsuario().getId()
                .equals(usuario.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Pagamento não encontrado.");
        }

        try {
            return pagamentoService.processarOrderMercadoPago(orderId);

        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    e.getMessage());

        } catch (RestClientException e) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "Não foi possível consultar o Mercado Pago.",
                    e);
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
}
