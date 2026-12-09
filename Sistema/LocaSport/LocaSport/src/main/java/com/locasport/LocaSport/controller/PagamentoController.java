
package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.config.HorarioLocaSport;
import com.locasport.LocaSport.dto.CheckoutCartaoResponse;
import com.locasport.LocaSport.model.MetodoCartao;

import com.locasport.LocaSport.Service.OrcamentoPagamentoService;
import com.locasport.LocaSport.Service.MercadoPagoService.CheckoutCartaoException;
import com.locasport.LocaSport.Service.PagamentoService;
import com.locasport.LocaSport.model.Pagamento;
import com.locasport.LocaSport.model.Reserva;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.PagamentoRepository;
import com.locasport.LocaSport.repository.UsuarioRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import org.springframework.transaction.annotation.Transactional;

@RestController
@RequestMapping("/api/pagamentos")
public class PagamentoController {
    private static final Logger log = LoggerFactory.getLogger(PagamentoController.class);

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

    @PostMapping("/cartao")
    public ResponseEntity<?> iniciarCartao(@RequestBody SolicitarCartao dados, @AuthenticationPrincipal Jwt jwt) {
        Usuario cliente = buscarCliente(jwt);
        try {
            return ResponseEntity.ok(pagamentoService.iniciarCartao(dados.reservaId(), dados.metodoPagamento(), cliente));
        } catch (ResponseStatusException erro) {
            if (erro.getStatusCode().equals(HttpStatus.CONFLICT)) {
                return erroCheckout(HttpStatus.CONFLICT, erro.getReason());
            }
            throw erro;
        } catch (IllegalArgumentException erro) {
            return erroCheckout(HttpStatus.BAD_REQUEST, erro.getMessage());
        } catch (CheckoutCartaoException erro) {
            return erroCheckout(HttpStatus.BAD_GATEWAY, erro.getMessage());
        } catch (IllegalStateException erro) {
            return erroCheckout(HttpStatus.BAD_GATEWAY, "O Mercado Pago não devolveu um checkout de cartão válido.");
        } catch (RestClientException erro) {
            return erroCheckout(HttpStatus.BAD_GATEWAY, "Não foi possível conectar ao Mercado Pago para iniciar o checkout.");
        }
    }

    private static ResponseEntity<ProblemDetail> erroCheckout(HttpStatus status, String mensagem) {
        return ResponseEntity.status(status).body(ProblemDetail.forStatusAndDetail(status, mensagem));
    }

    @GetMapping("/reservas/{reservaId}/cartao")
    public CheckoutCartaoResponse consultarCartao(@PathVariable Long reservaId, @AuthenticationPrincipal Jwt jwt) {
        return pagamentoService.consultarCartao(reservaId, buscarCliente(jwt));
    }

    public record SolicitarCartao(Long reservaId, MetodoCartao metodoPagamento) {}

    private Usuario buscarCliente(Jwt jwt) {
        Usuario usuario = buscarUsuarioAutenticado(jwt);
        if (!"Cliente".equalsIgnoreCase(usuario.getPerfil())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return usuario;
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

    @GetMapping("/reservas/{reservaId}/pix")
    @Transactional(readOnly = true)
    public PixDaReserva consultarPix(@PathVariable Long reservaId, @AuthenticationPrincipal Jwt jwt) {
        Usuario usuario = buscarUsuarioAutenticado(jwt);
        if (!"Cliente".equalsIgnoreCase(usuario.getPerfil())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }

        Pagamento pix = pagamentoRepository
                .findFirstByReserva_IdAndReserva_Usuario_IdAndMetodoPagamentoIgnoreCaseOrderByIdDesc(
                        reservaId, usuario.getId(), "PIX")
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pix da reserva não encontrado."));
        Reserva reserva = pix.getReserva();
        String statusReserva = reserva.getStatus() == null ? null : reserva.getStatus().getDescricao();
        String statusPix = pix.getStatus() == null ? null : pix.getStatus().getDescricao();
        LocalDateTime prazo = reserva.getDataExpiracao();
        LocalDateTime prazoPix = pix.getDataExpiracao();
        if (prazoPix != null && (pix.getDataCriacao() == null || !prazoPix.isBefore(pix.getDataCriacao()))
                && (prazo == null || prazoPix.isBefore(prazo))) {
            prazo = prazoPix;
        }

        long restante = prazo == null ? 0 : Math.max(0, Duration.between(HorarioLocaSport.agoraUtc(), prazo).toMillis());
        boolean pendente = "Pendente".equalsIgnoreCase(statusPix) && "Pendente".equalsIgnoreCase(statusReserva)
                && restante > 0
                && !pagamentoRepository.existsByReserva_IdAndStatus_DescricaoIgnoreCase(reservaId, "Aprovado");
        return new PixDaReserva(statusReserva, statusPix, restante,
                "Pendente".equalsIgnoreCase(statusPix) ? pix.getMercadoPagoOrderId() : null,
                pendente ? pix.getQrCodePix() : null,
                pendente ? pix.getQrCodeBase64() : null, pix.getValorTaxa());
    }

    public record PixDaReserva(String statusReserva, String statusPix, long restanteMs, String orderId,
            String codigoPix, String qrCodeBase64, BigDecimal valorTaxa) {}

    @PostMapping("/mercado-pago/{orderId}/processar")
    public Pagamento processarOrderMercadoPago(
            @PathVariable String orderId,
            @AuthenticationPrincipal Jwt jwt) {

        Usuario usuario = buscarUsuarioAutenticado(jwt);

        if (!pagamentoRepository.existsByMercadoPagoOrderIdAndReserva_Usuario_Id(orderId, usuario.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Pagamento não encontrado.");
        }

        try {
            return pagamentoService.processarOrderMercadoPago(orderId, null, usuario);

        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    e.getMessage());

        } catch (IllegalStateException e) {
            log.warn("Falha ao reconciliar o pagamento com o Mercado Pago.");
            throw e;
        } catch (RestClientException e) {
            log.warn("Falha de comunicação ao reconciliar o pagamento com o Mercado Pago.");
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
