package com.locasport.LocaSport;

import com.locasport.LocaSport.Service.PagamentoService;
import com.locasport.LocaSport.controller.MercadoPagoWebhookController;
import com.locasport.LocaSport.repository.NotificacaoMercadoPagoRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Simula notificações do Mercado Pago assinadas com a chave do webhook.
 */
class MercadoPagoWebhookControllerTest {

    private static final String SEGREDO = "segredo-de-teste";
    private static final String ORDER_ID = "ORD01TESTE123ABC";

    private PagamentoService pagamentoService;
    private NotificacaoMercadoPagoRepository notificacaoRepository;
    private MockMvc mockMvc;

    @BeforeEach
    void configurar() {
        pagamentoService = mock(PagamentoService.class);
        notificacaoRepository = mock(NotificacaoMercadoPagoRepository.class);
        when(notificacaoRepository.existsByNotificacaoId(anyString())).thenReturn(false);

        MercadoPagoWebhookController controller =
                new MercadoPagoWebhookController(pagamentoService, notificacaoRepository);
        ReflectionTestUtils.setField(controller, "webhookSecret", SEGREDO);

        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    private static String assinar(String segredo, String requestId, String ts) throws Exception {
        String manifesto = "id:" + ORDER_ID.toLowerCase() + ";request-id:" + requestId + ";ts:" + ts + ";";
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(segredo.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return "ts=" + ts + ",v1=" + HexFormat.of().formatHex(
                mac.doFinal(manifesto.getBytes(StandardCharsets.UTF_8)));
    }

    private static String corpo(String type, String action) {
        return """
                {"type":"%s","action":"%s","data":{"id":"%s"}}
                """.formatted(type, action, ORDER_ID);
    }

    @Test
    void aceitaAssinaturaComTimestampEmSegundos() throws Exception {
        String ts = String.valueOf(System.currentTimeMillis() / 1000);

        mockMvc.perform(post("/api/webhooks/mercado-pago")
                        .param("data.id", ORDER_ID)
                        .param("type", "order")
                        .header("x-request-id", "req-1")
                        .header("x-signature", assinar(SEGREDO, "req-1", ts))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("order", "order.processed")))
                .andExpect(status().isOk());

        verify(pagamentoService).processarOrderMercadoPago(ORDER_ID, false);
    }

    @Test
    void webhookRepetidoJaRegistradoNaoReprocessaAOrder() throws Exception {
        when(notificacaoRepository.existsByNotificacaoId(ORDER_ID + ":order.processed"))
                .thenReturn(false, true);
        String ts = String.valueOf(System.currentTimeMillis());

        for (int entrega = 0; entrega < 2; entrega++) {
            mockMvc.perform(post("/api/webhooks/mercado-pago")
                            .param("data.id", ORDER_ID)
                            .param("type", "order")
                            .header("x-request-id", "req-repetida")
                            .header("x-signature", assinar(SEGREDO, "req-repetida", ts))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(corpo("order", "order.processed")))
                    .andExpect(status().isOk());
        }

        verify(pagamentoService).processarOrderMercadoPago(ORDER_ID, false);
        verify(notificacaoRepository).saveAndFlush(any());
    }

    @Test
    void aceitaAssinaturaComTimestampEmMilissegundos() throws Exception {
        String ts = String.valueOf(System.currentTimeMillis());

        mockMvc.perform(post("/api/webhooks/mercado-pago")
                        .param("data.id", ORDER_ID)
                        .param("type", "order")
                        .header("x-request-id", "req-2")
                        .header("x-signature", assinar(SEGREDO, "req-2", ts))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("order", "order.processed")))
                .andExpect(status().isOk());

        verify(pagamentoService).processarOrderMercadoPago(ORDER_ID, false);
    }

    @Test
    void recusaAssinaturaComChaveErrada() throws Exception {
        String ts = String.valueOf(System.currentTimeMillis() / 1000);

        mockMvc.perform(post("/api/webhooks/mercado-pago")
                        .param("data.id", ORDER_ID)
                        .param("type", "order")
                        .header("x-request-id", "req-3")
                        .header("x-signature", assinar("chave-errada", "req-3", ts))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("order", "order.processed")))
                .andExpect(status().isUnauthorized());

        verify(pagamentoService, never()).processarOrderMercadoPago(anyString(), eq(false));
    }

    @Test
    void ignoraNotificacaoDeOutroTopico() throws Exception {
        mockMvc.perform(post("/api/webhooks/mercado-pago")
                        .param("data.id", ORDER_ID)
                        .param("type", "payment")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("payment", "payment.created")))
                .andExpect(status().isOk());

        verify(pagamentoService, never()).processarOrderMercadoPago(anyString(), eq(false));
    }
}
