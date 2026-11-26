
package com.locasport.LocaSport.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.locasport.LocaSport.Service.PagamentoService;
import com.locasport.LocaSport.model.NotificacaoMercadoPago;
import com.locasport.LocaSport.repository.NotificacaoMercadoPagoRepository;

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
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api/webhooks/mercado-pago")
public class MercadoPagoWebhookController {

    private static final long TOLERANCIA_ASSINATURA_MS = 300_000L;

    private final PagamentoService pagamentoService;
    private final NotificacaoMercadoPagoRepository notificacaoRepository;

    @Value("${MERCADO_PAGO_WEBHOOK_SECRET:}")
    private String webhookSecret;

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

            @RequestBody(required = false)
            JsonNode body,

            @RequestHeader(name = "x-signature", required = false)
            String assinatura,

            @RequestHeader(name = "x-request-id", required = false)
            String requestId) {

        if (webhookSecret == null || webhookSecret.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "A chave secreta do webhook não está configurada."
            );
        }

        if (body == null || body.isNull()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "O corpo da notificação está vazio."
            );
        }

        String orderIdBody = body.path("data").path("id").asText(null);

        if (orderIdBody == null || orderIdBody.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "O ID da Order não foi informado em data.id."
            );
        }

        if (orderIdParametro != null
                && !orderIdParametro.isBlank()
                && !orderIdParametro.equals(orderIdBody)) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "O ID da Order recebido na URL não corresponde ao corpo."
            );
        }

        String orderId = orderIdBody;

        String action = body.path("action").asText("");

        String tipo = tipoParametro;

        if (tipo == null || tipo.isBlank()) {
            if (action.toLowerCase(Locale.ROOT).startsWith("order.")) {
                tipo = "order";
            }
        }

        if (tipo == null || !"order".equalsIgnoreCase(tipo)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Tipo de notificação inválido."
            );
        }

        if (!action.isBlank()
                && !action.toLowerCase(Locale.ROOT).startsWith("order.")) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Ação de notificação incompatível com uma Order."
            );
        }

        if (requestId == null || requestId.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "O identificador da requisição não foi informado."
            );
        }

        if (!validarAssinatura(assinatura, requestId, orderId)) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Assinatura do webhook inválida ou expirada."
            );
        }

        // O x-request-id identifica a requisição recebida.
        String notificacaoId = requestId;

        if (notificacaoRepository.existsByNotificacaoId(notificacaoId)) {
            return ResponseEntity.ok().build();
        }

        try {
            pagamentoService.processarOrderMercadoPago(orderId);

        } catch (RestClientException e) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "Não foi possível consultar a Order no Mercado Pago.",
                    e
            );
        }

        NotificacaoMercadoPago registro = new NotificacaoMercadoPago();

        registro.setNotificacaoId(notificacaoId);
        registro.setOrderId(orderId);
        registro.setTipo(tipo);
        registro.setRecebidaEm(LocalDateTime.now());

        try {
            notificacaoRepository.saveAndFlush(registro);

        } catch (DataIntegrityViolationException e) {

            if (!notificacaoRepository.existsByNotificacaoId(notificacaoId)) {
                throw e;
            }
        }

        return ResponseEntity.ok().build();
    }

    private boolean validarAssinatura(
            String assinatura,
            String requestId,
            String orderId) {

        if (assinatura == null || assinatura.isBlank()
                || requestId == null || requestId.isBlank()
                || orderId == null || orderId.isBlank()) {
            return false;
        }

        Map<String, String> campos = new HashMap<>();

        for (String parte : assinatura.split(",")) {

            String[] chaveValor = parte.trim().split("=", 2);

            if (chaveValor.length == 2) {
                campos.put(
                        chaveValor[0].trim(),
                        chaveValor[1].trim()
                );
            }
        }

        String timestamp = campos.get("ts");
        String assinaturaRecebida = campos.get("v1");

        if (timestamp == null
                || assinaturaRecebida == null
                || !timestamp.matches("\\d+")
                || !assinaturaRecebida.matches("(?i)[0-9a-f]{64}")) {
            return false;
        }

        try {
            long timestampMs = Long.parseLong(timestamp);

            long diferenca = Math.abs(
                    System.currentTimeMillis() - timestampMs
            );

            if (diferenca > TOLERANCIA_ASSINATURA_MS) {
                return false;
            }

            String manifesto = "id:"
                    + orderId.toLowerCase(Locale.ROOT)
                    + ";request-id:" + requestId
                    + ";ts:" + timestamp
                    + ";";

            Mac mac = Mac.getInstance("HmacSHA256");

            SecretKeySpec chave = new SecretKeySpec(
                    webhookSecret.getBytes(StandardCharsets.UTF_8),
                    "HmacSHA256"
            );

            mac.init(chave);

            byte[] hash = mac.doFinal(
                    manifesto.getBytes(StandardCharsets.UTF_8)
            );

            StringBuilder hexadecimal = new StringBuilder();

            for (byte b : hash) {
                hexadecimal.append(String.format("%02x", b & 0xff));
            }

            byte[] calculada = hexadecimal.toString()
                    .getBytes(StandardCharsets.US_ASCII);

            byte[] recebida = assinaturaRecebida
                    .toLowerCase(Locale.ROOT)
                    .getBytes(StandardCharsets.US_ASCII);

            return MessageDigest.isEqual(calculada, recebida);

        } catch (Exception e) {
            return false;
        }
    }
}
