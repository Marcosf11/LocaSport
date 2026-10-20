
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

                boolean pagamentoPendente = pagamentoRepository.existsByReserva_IdAndStatus_DescricaoIgnoreCase(
                                reserva.getId(), "Pendente");

                boolean pagamentoAprovado = pagamentoRepository.existsByReserva_IdAndStatus_DescricaoIgnoreCase(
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

                BigDecimal percentual = reserva.getQuadra().getArena().getPercentualTaxaReserva();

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

                String chaveIdempotencia = "locasport-pagamento-" + salvo.getId();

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

                if (!(transactionsObj instanceof Map<?, ?> transactions)) {
                        throw new IllegalStateException(
                                        "O Mercado Pago não retornou os dados da transação Pix.");
                }

                Object paymentsObj = transactions.get("payments");

                if (!(paymentsObj instanceof List<?> payments)
                                || payments.isEmpty()
                                || !(payments.get(0) instanceof Map<?, ?> primeiroPagamento)) {
                        throw new IllegalStateException(
                                        "O Mercado Pago não retornou os dados do pagamento Pix.");
                }

                Object paymentId = primeiroPagamento.get("id");

                if (paymentId == null) {
                        throw new IllegalStateException(
                                        "O Mercado Pago não retornou o ID do pagamento Pix.");
                }

                Object methodObj = primeiroPagamento.get("payment_method");

                if (!(methodObj instanceof Map<?, ?> paymentMethod)) {
                        throw new IllegalStateException(
                                        "O Mercado Pago não retornou os dados do método Pix.");
                }

                Object qrCode = paymentMethod.get("qr_code");

                if (qrCode == null || qrCode.toString().isBlank()) {
                        throw new IllegalStateException(
                                        "O Mercado Pago não retornou o código Pix para pagamento.");
                }

                salvo.setMercadoPagoPaymentId(paymentId.toString());
                salvo.setQrCodePix(qrCode.toString());

                Object qrBase64 = paymentMethod.get("qr_code_base64");

                if (qrBase64 != null && !qrBase64.toString().isBlank()) {
                        salvo.setQrCodeBase64(qrBase64.toString());
                }

                Object expiracao = primeiroPagamento.get("date_of_expiration");

                if (expiracao != null) {
                        try {
                                salvo.setDataExpiracao(
                                                OffsetDateTime.parse(expiracao.toString()).toLocalDateTime());
                        } catch (DateTimeParseException e) {
                                throw new IllegalStateException(
                                                "O Mercado Pago retornou uma data de expiração inválida.", e);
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

                // Valida a referência externa da Order.
                String referenciaEsperada = "locasport-pagamento-" + pagamento.getId();

                if (!referenciaEsperada.equals(
                                String.valueOf(order.get("external_reference")))) {
                        throw new IllegalStateException(
                                        "A referência externa da Order não corresponde ao pagamento.");
                }

                // Valida o valor total da Order.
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

                // Só confirma quando a Order estiver efetivamente processada e creditada.
                String status = String.valueOf(order.get("status"));
                String detalhe = String.valueOf(order.get("status_detail"));

                if (!"processed".equalsIgnoreCase(status)
                                || !"accredited".equalsIgnoreCase(detalhe)) {
                        return pagamento;
                }

                confirmarPagamentoMercadoPago(orderId);

                return pagamentoRepository
                                .findByMercadoPagoOrderId(orderId)
                                .orElseThrow(() -> new ResponseStatusException(
                                                HttpStatus.NOT_FOUND,
                                                "Pagamento não encontrado para esse pedido."));
        }

        @Transactional
        public void confirmarPagamentoMercadoPago(String orderId) {

                if (orderId == null || orderId.isBlank()) {
                        throw new IllegalArgumentException(
                                        "O ID do pedido do Mercado Pago é obrigatório.");
                }

                Pagamento pagamento = pagamentoRepository
                                .findByMercadoPagoOrderId(orderId)
                                .orElseThrow(() -> new ResponseStatusException(
                                                HttpStatus.NOT_FOUND,
                                                "Pagamento não encontrado para o pedido informado."));

                Reserva reserva = reservaRepository
                                .buscarPorIdComBloqueio(pagamento.getReserva().getId())
                                .orElseThrow(() -> new ResponseStatusException(
                                                HttpStatus.NOT_FOUND,
                                                "Reserva não encontrada."));

                String statusPagamento = pagamento.getStatus() == null
                                ? ""
                                : pagamento.getStatus().getDescricao();

                if ("Aprovado".equalsIgnoreCase(statusPagamento)) {
                        return;
                }

                boolean pagamentoPendente = "Pendente".equalsIgnoreCase(statusPagamento);

                boolean pagamentoExpirado = "Expirado".equalsIgnoreCase(statusPagamento);

                if (!pagamentoPendente && !pagamentoExpirado) {
                        throw new IllegalStateException(
                                        "O pagamento não está pendente nem expirado e não pode ser confirmado.");
                }

                LocalDateTime agora = LocalDateTime.now();

                String statusReserva = reserva.getStatus() == null
                                ? ""
                                : reserva.getStatus().getDescricao();

                boolean reservaPendente = "Pendente".equalsIgnoreCase(statusReserva);

                boolean reservaConfirmada = "Confirmada".equalsIgnoreCase(statusReserva);

                boolean reservaExpirada = reserva.getDataExpiracao() != null
                                && !reserva.getDataExpiracao().isAfter(agora);

                PagamentoStatus aprovado = pagamentoStatusRepository
                                .findByDescricaoIgnoreCase("Aprovado")
                                .orElseThrow(() -> new IllegalStateException(
                                                "Status de pagamento Aprovado não cadastrado."));

                // O Mercado Pago confirmou o recebimento real.
                pagamento.setStatus(aprovado);
                pagamento.setDataConfirmacao(agora);

                String acaoLog;

                if (reservaPendente && !reservaExpirada) {

                        ReservaStatus confirmada = reservaStatusRepository
                                        .findByDescricaoIgnoreCase("Confirmada")
                                        .orElseThrow(() -> new IllegalStateException(
                                                        "Status de reserva Confirmada não cadastrado."));

                        reserva.setStatus(confirmada);
                        reservaRepository.save(reserva);

                        acaoLog = "PagamentoAprovadoMercadoPago";

                } else if (reservaConfirmada) {

                        acaoLog = "PagamentoAprovadoMercadoPago";

                } else {

                        // Não reativa uma reserva cancelada ou com prazo expirado.
                        acaoLog = "PagamentoAprovadoMercadoPagoReservaCanceladaOuExpirada";
                }

                pagamentoRepository.save(pagamento);

                LogPagamento log = new LogPagamento();
                log.setAcao(acaoLog);
                log.setData_hora(agora);
                log.setUsuario(null);
                log.setPagamento(pagamento);

                logPagamentoRepository.save(log);
        }

        @Transactional
        public Reserva confirmarReservaSemTaxa(
                        Long reservaId, Usuario usuario) {

                validarUsuario(usuario);

                Reserva reserva = reservaRepository
                                .buscarPorIdComBloqueio(reservaId)
                                .orElseThrow(() -> new ResponseStatusException(
                                                HttpStatus.NOT_FOUND,
                                                "Reserva não encontrada."));

                validarProprietarioReserva(reserva, usuario);

                if (reserva.getStatus() == null
                                || !"Pendente".equalsIgnoreCase(
                                                reserva.getStatus().getDescricao())) {
                        throw new IllegalArgumentException(
                                        "Somente reservas pendentes podem ser confirmadas.");
                }

                if (reserva.getData() == null
                                || reserva.getHora_Inicio() == null) {
                        throw new IllegalArgumentException(
                                        "A reserva precisa ter data e horário de início.");
                }

                LocalDateTime inicioReserva = LocalDateTime.of(
                                reserva.getData(),
                                reserva.getHora_Inicio());

                if (!inicioReserva.isAfter(LocalDateTime.now())) {
                        throw new IllegalArgumentException(
                                        "Não é possível confirmar uma reserva cujo horário já começou.");
                }

                if (reserva.getQuadra() == null
                                || reserva.getQuadra().getArena() == null) {
                        throw new IllegalArgumentException(
                                        "A reserva precisa estar vinculada a uma arena.");
                }

                BigDecimal percentual = reserva.getQuadra()
                                .getArena()
                                .getPercentualTaxaReserva();

                if (percentual == null
                                || percentual.compareTo(BigDecimal.ZERO) != 0) {
                        throw new IllegalArgumentException(
                                        "Este fluxo só pode ser usado quando a taxa é 0%.");
                }

                if (pagamentoRepository.existsByReserva_Id(reservaId)) {
                        throw new IllegalStateException(
                                        "Já existe um pagamento associado a esta reserva.");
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

        @Transactional
        public void expirarPagamentosPendentes() {

                LocalDateTime agora = LocalDateTime.now();

                List<Pagamento> pagamentosExpirados = pagamentoRepository.buscarPagamentosPendentesExpirados(agora);

                if (pagamentosExpirados.isEmpty()) {
                        return;
                }

                PagamentoStatus statusExpirado = pagamentoStatusRepository
                                .findByDescricaoIgnoreCase("Expirado")
                                .orElseThrow(() -> new IllegalStateException(
                                                "Status de pagamento Expirado não cadastrado."));

                for (Pagamento pagamento : pagamentosExpirados) {

                        if (pagamento.getStatus() == null
                                        || !"Pendente".equalsIgnoreCase(
                                                        pagamento.getStatus().getDescricao())) {
                                continue;
                        }

                        pagamento.setStatus(statusExpirado);
                        pagamentoRepository.save(pagamento);

                        LogPagamento log = new LogPagamento();
                        log.setAcao("PagamentoPixExpirado");
                        log.setData_hora(agora);
                        log.setUsuario(null);
                        log.setPagamento(pagamento);

                        logPagamentoRepository.save(log);
                }
        }
}
