
package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.model.*;
import com.locasport.LocaSport.repository.*;

import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PagamentoService {

    private final PagamentoRepository pagamentoRepository;
    private final LogPagamentoRepository logPagamentoRepository;
    private final PagamentoStatusRepository pagamentoStatusRepository;
    private final ReservaRepository reservaRepository;
    private final ReservaStatusRepository reservaStatusRepository;
    private final LogReservaRepository logReservaRepository;
    private final MercadoPagoService mercadoPagoService;

    public PagamentoService(
            PagamentoRepository pagamentoRepository,
            LogPagamentoRepository logPagamentoRepository,
            PagamentoStatusRepository pagamentoStatusRepository,
            ReservaRepository reservaRepository,
            ReservaStatusRepository reservaStatusRepository,
            LogReservaRepository logReservaRepository,
            MercadoPagoService mercadoPagoService) {

        this.pagamentoRepository = pagamentoRepository;
        this.logPagamentoRepository = logPagamentoRepository;
        this.pagamentoStatusRepository = pagamentoStatusRepository;
        this.reservaRepository = reservaRepository;
        this.reservaStatusRepository = reservaStatusRepository;
        this.logReservaRepository = logReservaRepository;
        this.mercadoPagoService = mercadoPagoService;
    }

    @Transactional
    public Pagamento salvar(Pagamento pagamento, Usuario usuario) {

        if (pagamento == null || pagamento.getReserva() == null
                || pagamento.getReserva().getId() == null) {
            throw new IllegalArgumentException(
                    "Informe uma reserva já cadastrada.");
        }

        validarUsuario(usuario);

        Reserva reserva = reservaRepository.buscarPorIdComBloqueio(
                pagamento.getReserva().getId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Reserva não encontrada."));

        validarProprietarioReserva(reserva, usuario);

        if (reserva.getStatus() == null
                || !"Pendente".equalsIgnoreCase(
                        reserva.getStatus().getDescricao())) {
            throw new IllegalArgumentException(
                    "Só é possível pagar uma reserva pendente.");
        }

        boolean pagamentoPendente =
                pagamentoRepository.existsByReserva_IdAndStatus_DescricaoIgnoreCase(
                        reserva.getId(), "Pendente");

        boolean pagamentoAprovado =
                pagamentoRepository.existsByReserva_IdAndStatus_DescricaoIgnoreCase(
                        reserva.getId(), "Aprovado");

        if (pagamentoPendente) {
            throw new IllegalArgumentException(
                    "Esta reserva já possui um pagamento pendente.");
        }

        if (pagamentoAprovado) {
            throw new IllegalArgumentException(
                    "Esta reserva já possui um pagamento aprovado.");
        }

        if (reserva.getValor() == null
                || reserva.getValor().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                    "A reserva precisa possuir um valor válido.");
        }

        if (reserva.getQuadra() == null
                || reserva.getQuadra().getArena() == null) {
            throw new IllegalArgumentException(
                    "A reserva precisa estar vinculada a uma arena.");
        }

        BigDecimal percentual =
                reserva.getQuadra().getArena().getPercentualTaxaReserva();

        if (percentual == null
                || percentual.compareTo(BigDecimal.ZERO) < 0
                || percentual.compareTo(new BigDecimal("100")) > 0) {
            throw new IllegalArgumentException(
                    "O percentual deve estar entre 0 e 100.");
        }

        if (percentual.compareTo(BigDecimal.ZERO) == 0) {
            throw new IllegalArgumentException(
                    "A taxa é 0%. A reserva deve seguir o fluxo sem pagamento antecipado.");
        }

        String metodo = pagamento.getMetodoPagamento();

        if (metodo == null || !metodo.trim().equalsIgnoreCase("PIX")) {
            throw new IllegalArgumentException(
                    "No momento, somente Pix está integrado.");
        }

        BigDecimal valorTotal = reserva.getValor()
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal valorTaxa = valorTotal.multiply(percentual)
                .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);

        if (valorTaxa.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                    "O valor da taxa precisa ser maior que zero para gerar o Pix.");
        }

        BigDecimal valorRestante = valorTotal.subtract(valorTaxa)
                .setScale(2, RoundingMode.HALF_UP);

        pagamento.setReserva(reserva);
        pagamento.setValorTotal(valorTotal);
        pagamento.setPercentualTaxa(percentual);
        pagamento.setValorTaxa(valorTaxa);
        pagamento.setValorRestante(valorRestante);
        pagamento.setMetodoPagamento("PIX");
        pagamento.setDataCriacao(LocalDateTime.now());
        pagamento.setStatus(buscarStatusPagamento("Pendente"));

        Pagamento salvo = pagamentoRepository.saveAndFlush(pagamento);
        registrarLog(salvo, usuario, "Criacao");

        Usuario pagador = reserva.getUsuario();

        if (pagador == null || pagador.getEmail() == null
                || pagador.getEmail().isBlank()) {
            throw new IllegalArgumentException(
                    "O usuário da reserva precisa possuir um e-mail cadastrado.");
        }

        String chaveIdempotencia =
                "locasport-pagamento-" + salvo.getId();

        Map<?, ?> resposta = mercadoPagoService.criarOrderPix(
                salvo.getId(),
                valorTaxa,
                pagador.getEmail(),
                chaveIdempotencia);

        if (resposta == null || resposta.get("id") == null) {
            throw new IllegalStateException(
                    "O Mercado Pago não retornou o ID da Order.");
        }

        salvo.setMercadoPagoOrderId(resposta.get("id").toString());

        Object transactionsObj = resposta.get("transactions");

        if (transactionsObj instanceof Map<?, ?> transactions) {
            Object paymentsObj = transactions.get("payments");

            if (paymentsObj instanceof List<?> payments
                    && !payments.isEmpty()
                    && payments.get(0) instanceof Map<?, ?> primeiroPagamento) {

                Object paymentId = primeiroPagamento.get("id");

                if (paymentId != null) {
                    salvo.setMercadoPagoPaymentId(paymentId.toString());
                }

                Object methodObj = primeiroPagamento.get("payment_method");

                if (methodObj instanceof Map<?, ?> paymentMethod) {
                    Object qrCode = paymentMethod.get("qr_code");
                    Object qrBase64 = paymentMethod.get("qr_code_base64");

                    if (qrCode != null) {
                        salvo.setQrCodePix(qrCode.toString());
                    }

                    if (qrBase64 != null) {
                        salvo.setQrCodeBase64(qrBase64.toString());
                    }
                }

                Object expiracao = primeiroPagamento.get("date_of_expiration");

                if (expiracao != null) {
                    try {
                        salvo.setDataExpiracao(
                                OffsetDateTime.parse(expiracao.toString())
                                        .toLocalDateTime());
                    } catch (DateTimeParseException e) {
                        throw new IllegalStateException(
                                "O Mercado Pago retornou uma data de expiração inválida.",
                                e);
                    }
                }
            }
        }

        return pagamentoRepository.save(salvo);
    }

    @Transactional
    public Pagamento simularResultado(
            Long pagamentoId, Usuario usuario, boolean aprovado) {

        validarUsuario(usuario);

        Pagamento pagamento = pagamentoRepository.findById(pagamentoId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Pagamento não encontrado."));

        Reserva reserva = reservaRepository.buscarPorIdComBloqueio(
                pagamento.getReserva().getId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Reserva não encontrada."));

        validarProprietarioReserva(reserva, usuario);

        if (reserva.getStatus() == null
                || !"Pendente".equalsIgnoreCase(
                        reserva.getStatus().getDescricao())) {
            throw new IllegalArgumentException(
                    "Só é possível processar pagamentos de reservas pendentes.");
        }

        if (pagamento.getStatus() == null
                || !"Pendente".equalsIgnoreCase(
                        pagamento.getStatus().getDescricao())) {
            throw new IllegalArgumentException(
                    "Somente pagamentos pendentes podem ser processados.");
        }

        pagamento.setStatus(buscarStatusPagamento(
                aprovado ? "Aprovado" : "Recusado"));

        if (aprovado) {
            pagamento.setDataConfirmacao(LocalDateTime.now());

            ReservaStatus confirmada = reservaStatusRepository
                    .findByDescricaoIgnoreCase("Confirmada")
                    .orElseThrow(() -> new IllegalStateException(
                            "Status de reserva Confirmada não cadastrado."));

            reserva.setStatus(confirmada);
            reservaRepository.save(reserva);
        }

        Pagamento atualizado = pagamentoRepository.save(pagamento);

        registrarLog(
                atualizado,
                usuario,
                aprovado ? "PagamentoAprovado" : "PagamentoRecusado");

        return atualizado;
    }

    /**
     * Consulta a Order na API antes de processar a confirmação.
     * O controller só deve chamar este método após validar a assinatura
     * da notificação recebida.
     */
    @Transactional
    public Pagamento processarOrderMercadoPago(String orderId) {

        if (orderId == null || orderId.isBlank()) {
            throw new IllegalArgumentException(
                    "O ID do pedido do Mercado Pago é obrigatório.");
        }

        Map<?, ?> order = mercadoPagoService.consultarOrder(orderId);

        if (order == null
                || !orderId.equals(String.valueOf(order.get("id")))) {
            throw new IllegalStateException(
                    "A Order consultada não corresponde ao pedido recebido.");
        }

        Pagamento pagamento = pagamentoRepository
                .findByMercadoPagoOrderId(orderId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Pagamento não encontrado para esse pedido."));

        String status = String.valueOf(order.get("status"));
        String detalhe = String.valueOf(order.get("status_detail"));

        if (!"processed".equalsIgnoreCase(status)
                || !"accredited".equalsIgnoreCase(detalhe)) {
            return pagamento;
        }

        // Confere a referência externa criada pelo próprio LocaSport.
        String referenciaEsperada =
                "locasport-pagamento-" + pagamento.getId();

        if (!referenciaEsperada.equals(
                String.valueOf(order.get("external_reference")))) {
            throw new IllegalStateException(
                    "A referência externa da Order não corresponde ao pagamento.");
        }

        // Confere o valor total da Order.
        BigDecimal totalOrder;

        try {
            totalOrder = new BigDecimal(
                    String.valueOf(order.get("total_amount")));
        } catch (NumberFormatException | NullPointerException e) {
            throw new IllegalStateException(
                    "O Mercado Pago retornou um valor total inválido.", e);
        }

        if (pagamento.getValorTaxa() == null
                || totalOrder.compareTo(pagamento.getValorTaxa()) != 0) {
            throw new IllegalStateException(
                    "O valor da Order não corresponde à taxa do pagamento.");
        }

        return confirmarPagamentoMercadoPago(orderId);
    }

    @Transactional
    public Pagamento confirmarPagamentoMercadoPago(String orderId) {

        Pagamento pagamento = pagamentoRepository
                .findByMercadoPagoOrderId(orderId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Pagamento não encontrado para esse pedido."));

        Reserva reserva = reservaRepository.buscarPorIdComBloqueio(
                pagamento.getReserva().getId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Reserva não encontrada."));

        if (pagamento.getStatus() != null
                && "Aprovado".equalsIgnoreCase(
                        pagamento.getStatus().getDescricao())) {
            return pagamento;
        }

        if (pagamento.getStatus() == null
                || !"Pendente".equalsIgnoreCase(
                        pagamento.getStatus().getDescricao())
                || reserva.getStatus() == null
                || !"Pendente".equalsIgnoreCase(
                        reserva.getStatus().getDescricao())) {
            return pagamento;
        }

        pagamento.setStatus(buscarStatusPagamento("Aprovado"));
        pagamento.setDataConfirmacao(LocalDateTime.now());

        ReservaStatus confirmada = reservaStatusRepository
                .findByDescricaoIgnoreCase("Confirmada")
                .orElseThrow(() -> new IllegalStateException(
                        "Status de reserva Confirmada não cadastrado."));

        reserva.setStatus(confirmada);
        reservaRepository.save(reserva);

        Pagamento atualizado = pagamentoRepository.save(pagamento);

        registrarLog(
                atualizado,
                null,
                "PagamentoAprovadoMercadoPago");

        return atualizado;
    }

    @Transactional
    public Reserva confirmarReservaSemTaxa(
            Long reservaId, Usuario usuario) {

        validarUsuario(usuario);

        Reserva reserva = reservaRepository.findById(reservaId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Reserva não encontrada."));

        validarProprietarioReserva(reserva, usuario);

        if (reserva.getQuadra() == null
                || reserva.getQuadra().getArena() == null) {
            throw new IllegalArgumentException(
                    "A reserva precisa estar vinculada a uma arena.");
        }

        BigDecimal percentual =
                reserva.getQuadra().getArena().getPercentualTaxaReserva();

        if (percentual == null
                || percentual.compareTo(BigDecimal.ZERO) != 0) {
            throw new IllegalArgumentException(
                    "Este fluxo só pode ser usado quando a taxa é 0%.");
        }

        ReservaStatus confirmada = reservaStatusRepository
                .findByDescricaoIgnoreCase("Confirmada")
                .orElseThrow(() -> new IllegalStateException(
                        "Status de reserva Confirmada não cadastrado."));

        reserva.setStatus(confirmada);
        Reserva reservaSalva = reservaRepository.save(reserva);

        LogReserva log = new LogReserva();
        log.setAcao("ConfirmacaoSemTaxa");
        log.setData_hora(LocalDateTime.now());
        log.setUsuario(usuario);
        log.setReserva(reservaSalva);
        logReservaRepository.save(log);

        return reservaSalva;
    }

    private PagamentoStatus buscarStatusPagamento(String descricao) {
        return pagamentoStatusRepository
                .findByDescricaoIgnoreCase(descricao)
                .orElseThrow(() -> new IllegalStateException(
                        "Status " + descricao + " não cadastrado."));
    }

    private void validarUsuario(Usuario usuario) {
        if (usuario == null || usuario.getId() == null) {
            throw new IllegalArgumentException(
                    "Informe um usuário válido.");
        }
    }

    private void validarProprietarioReserva(
            Reserva reserva, Usuario usuario) {

        if (reserva.getUsuario() == null
                || reserva.getUsuario().getId() == null
                || !reserva.getUsuario().getId().equals(usuario.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Você não tem permissão para acessar esta reserva.");
        }
    }

    private void registrarLog(
            Pagamento pagamento, Usuario usuario, String acao) {

        LogPagamento log = new LogPagamento();
        log.setAcao(acao);
        log.setData_hora(LocalDateTime.now());
        log.setUsuario(usuario);
        log.setPagamento(pagamento);

        logPagamentoRepository.save(log);
    }
}
