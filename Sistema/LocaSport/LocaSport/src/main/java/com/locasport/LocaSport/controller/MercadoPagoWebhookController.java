package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.config.HorarioLocaSport;

import com.locasport.LocaSport.Service.PagamentoService;
import com.locasport.LocaSport.model.NotificacaoMercadoPago;
import com.locasport.LocaSport.repository.NotificacaoMercadoPagoRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api/webhooks/mercado-pago")
public class MercadoPagoWebhookController {

    private static final Logger log =
            LoggerFactory.getLogger(MercadoPagoWebhookController.class);

    // Diferença máxima aceita entre o horário da assinatura e o servidor.
    private static final long TOLERANCIA_ASSINATURA_MS = 600_000L;

    // Valores de "ts" abaixo disso estão em segundos (ex.: 1704908010),
    // acima estão em milissegundos (ex.: 1704908010000).
    private static final long LIMITE_TS_EM_SEGUNDOS = 100_000_000_000L;

    private final PagamentoService pagamentoService;
    private final NotificacaoMercadoPagoRepository notificacaoRepository;

    @Value("${MERCADO_PAGO_WEBHOOK_SECRET:}")
    private String webhookSecret;

    @Value("${mercadopago.cartao.webhook-secret:}")
    private String webhookSecretCartao;

    public MercadoPagoWebhookController(
            PagamentoService pagamentoService,
            NotificacaoMercadoPagoRepository notificacaoRepository) {

        this.pagamentoService = pagamentoService;
        this.notificacaoRepository = notificacaoRepository;
    }

    @PostMapping
    public ResponseEntity<Void> receberNotificacao(

            @RequestParam(name = "data.id", required = false)
            String orderIdParametro,

            @RequestParam(name = "type", required = false)
            String tipoParametro,

            /*
             * O corpo é lido como Map (e não como JsonNode): o Spring Boot 4
             * usa o Jackson 3, que não sabe criar o JsonNode do Jackson 2
             * (com.fasterxml). Com JsonNode, toda notificação falhava aqui.
             */
            @RequestBody(required = false)
            Map<String, Object> body,

            @RequestHeader(name = "x-signature", required = false)
            String assinatura,

            @RequestHeader(name = "x-request-id", required = false)
            String requestId) {

        return receber(orderIdParametro, tipoParametro, body, assinatura, requestId, false);
    }

    @PostMapping("/cartao")
    public ResponseEntity<Void> receberNotificacaoCartao(
            @RequestParam(name = "data.id") String orderId,
            @RequestParam(name = "type", required = false) String tipo,
            @RequestBody(required = false) Map<String, Object> body,
            @RequestHeader(name = "x-signature", required = false) String assinatura,
            @RequestHeader(name = "x-request-id", required = false) String requestId) {
        return receber(orderId, tipo, body, assinatura, requestId, true);
    }

    private ResponseEntity<Void> receber(String orderIdParametro, String tipoParametro,
            Map<String, Object> body, String assinatura, String requestId, boolean checkoutPro) {
        String segredo = checkoutPro ? webhookSecretCartao : webhookSecret;
        if (segredo == null || segredo.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "A chave secreta do webhook não está configurada.");
        }

        if (body == null || body.isEmpty()) {
            log.warn("Webhook recusado: corpo vazio.");
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "O corpo da notificação está vazio.");
        }

        String tipo = tipoParametro;
        if (tipo == null || tipo.isBlank()) {
            tipo = texto(body, "type");
        }

        String action = texto(body, "action");

        /*
         * Notificações de outros tópicos (ex.: "payment" ou testes do painel)
         * não interessam a este fluxo. Responder 200 evita que o Mercado Pago
         * fique reenviando a mesma notificação.
         */
        boolean eventoOrder = "order".equalsIgnoreCase(tipo)
                && action.toLowerCase(Locale.ROOT).startsWith("order.");
        if (!checkoutPro && !eventoOrder) {
            log.info("Webhook ignorado: tópico não é de Order.");
            return ResponseEntity.ok().build();
        }

        String orderIdBody = body.get("data") instanceof Map<?, ?> data
                ? texto(data, "id")
                : "";

        /*
         * O Mercado Pago usa o data.id da URL no manifesto da assinatura.
         * Se ele não vier na URL, usamos o do corpo.
         */
        String orderId = (orderIdParametro == null || orderIdParametro.isBlank())
                ? orderIdBody.trim()
                : orderIdParametro.trim();

        if (orderId.isBlank() || (checkoutPro && (orderIdParametro.isBlank()
                || !orderId.matches("[A-Za-z0-9_-]{1,120}")))) {
            log.warn("Webhook recusado: ID da Order não informado.");
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "O ID da Order não foi informado.");
        }

        if (!orderIdBody.isBlank() && !orderId.equalsIgnoreCase(orderIdBody.trim())) {
            log.warn("Webhook recusado: identificador da URL diverge do corpo.");
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "O ID da Order da URL não corresponde ao ID do corpo.");
        }

        String motivoAssinaturaInvalida = validarAssinatura(assinatura, requestId, orderId, segredo);

        if (motivoAssinaturaInvalida != null) {
            log.warn("Webhook recusado: {}", motivoAssinaturaInvalida);
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Assinatura do webhook inválida.");
        }

        /*
         * Cada transição da Order é identificada separadamente.
         * Exemplo: ORDER_ID:order.action_required / ORDER_ID:order.processed
         */
        if (checkoutPro && !eventoOrder) return ResponseEntity.ok().build();

        String notificacaoId = checkoutPro
                ? "cartao:" + java.util.UUID.nameUUIDFromBytes((orderId + ":" + requestId).getBytes(StandardCharsets.UTF_8))
                : orderId + ":" + action;

        if (notificacaoRepository.existsByNotificacaoId(notificacaoId)) {
            log.info("Webhook duplicado ignorado: {}", notificacaoId);
            return ResponseEntity.ok().build();
        }

        /*
         * A confirmação não usa o JSON recebido: o serviço consulta a Order
         * diretamente no Mercado Pago e confere o status real.
         */
        try {
            pagamentoService.processarOrderMercadoPago(orderId, checkoutPro);

        } catch (ResponseStatusException e) {
            if (e.getStatusCode() == HttpStatus.NOT_FOUND) {
                // Order que não pertence a nenhum pagamento do sistema: não adianta reenviar.
                log.warn("Webhook: Order não corresponde a um pagamento conhecido.");
                return ResponseEntity.ok().build();
            }
            pagamentoService.registrarFalhaReconciliacao(orderId, null, true, e);
            log.error("Webhook: erro ao processar Order. HTTP={}", e.getStatusCode().value());
            throw e;

        } catch (RestClientException e) {
            pagamentoService.registrarFalhaReconciliacao(orderId, null, true, e);
            log.error("Webhook: falha de comunicação ao consultar a Order no Mercado Pago.");
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "Não foi possível consultar a Order no Mercado Pago.",
                    e);

        } catch (RuntimeException e) {
            pagamentoService.registrarFalhaReconciliacao(orderId, null, true, e);
            log.error("Webhook: falha de processamento da Order no Mercado Pago.");
            throw e;
        }

        NotificacaoMercadoPago registro = new NotificacaoMercadoPago();
        registro.setNotificacaoId(notificacaoId);
        registro.setOrderId(orderId);
        registro.setTipo(tipo);
        registro.setRecebidaEm(HorarioLocaSport.agoraUtc());

        try {
            notificacaoRepository.saveAndFlush(registro);
        } catch (DataIntegrityViolationException e) {
            if (!notificacaoRepository.existsByNotificacaoId(notificacaoId)) {
                throw e;
            }
        }

        log.info("Webhook processado com sucesso: {}", notificacaoId);
        return ResponseEntity.ok().build();
    }

    private static String texto(Map<?, ?> mapa, String chave) {
        if (mapa == null) {
            return "";
        }
        Object valor = mapa.get(chave);
        return valor == null ? "" : valor.toString();
    }

    /**
     * Valida o cabeçalho x-signature conforme a documentação do Mercado Pago.
     * Manifesto: "id:{data.id};request-id:{x-request-id};ts:{ts};"
     *
     * @return null se a assinatura for válida; caso contrário, o motivo da recusa.
     */
    private String validarAssinatura(
            String assinatura,
            String requestId,
            String orderId,
            String segredo) {

        if (assinatura == null || assinatura.isBlank()) {
            return "cabeçalho x-signature ausente";
        }

        if (requestId == null || requestId.isBlank()) {
            return "cabeçalho x-request-id ausente";
        }

        Map<String, String> campos = new HashMap<>();

        for (String parte : assinatura.split(",")) {
            String[] chaveValor = parte.trim().split("=", 2);
            if (chaveValor.length == 2) {
                campos.put(chaveValor[0].trim(), chaveValor[1].trim());
            }
        }

        String timestamp = campos.get("ts");
        String assinaturaRecebida = campos.get("v1");

        if (timestamp == null || !timestamp.matches("\\d{1,18}")) {
            return "campo ts ausente ou inválido no x-signature";
        }

        if (assinaturaRecebida == null
                || !assinaturaRecebida.matches("(?i)[0-9a-f]{64}")) {
            return "campo v1 ausente ou inválido no x-signature";
        }

        long ts = Long.parseLong(timestamp);
        long timestampMs = ts < LIMITE_TS_EM_SEGUNDOS ? ts * 1000L : ts;
        long diferenca = Math.abs(System.currentTimeMillis() - timestampMs);

        if (diferenca > TOLERANCIA_ASSINATURA_MS) {
            return "assinatura expirada (diferença de " + (diferenca / 1000) + " segundos)";
        }

        // O próprio Mercado Pago orienta usar o data.id em minúsculas.
        String manifesto = "id:" + orderId.toLowerCase(Locale.ROOT)
                + ";request-id:" + requestId
                + ";ts:" + timestamp
                + ";";

        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(
                    segredo.trim().getBytes(StandardCharsets.UTF_8),
                    "HmacSHA256"));

            byte[] hash = mac.doFinal(manifesto.getBytes(StandardCharsets.UTF_8));

            StringBuilder hexadecimal = new StringBuilder();
            for (byte b : hash) {
                hexadecimal.append(String.format("%02x", b & 0xff));
            }

            boolean confere = MessageDigest.isEqual(
                    hexadecimal.toString().getBytes(StandardCharsets.US_ASCII),
                    assinaturaRecebida.toLowerCase(Locale.ROOT)
                            .getBytes(StandardCharsets.US_ASCII));

            return confere
                    ? null
                    : "HMAC não confere";

        } catch (Exception e) {
            return "erro ao calcular HMAC: " + e.getMessage();
        }
    }
}
