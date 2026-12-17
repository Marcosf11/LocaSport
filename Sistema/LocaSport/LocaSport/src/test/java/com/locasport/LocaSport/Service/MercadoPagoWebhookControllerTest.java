package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.controller.MercadoPagoWebhookController;
import com.locasport.LocaSport.model.NotificacaoMercadoPago;
import com.locasport.LocaSport.repository.NotificacaoMercadoPagoRepository;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MercadoPagoWebhookControllerTest {
    private static final String SEGREDO = "segredo-de-teste";
    private static final String ORDER_ID = "ORD01TESTE123ABC";
    private static final LocalDateTime AGORA = LocalDateTime.parse("2026-11-26T17:40:00");
    private static final long ID_INBOX = 42L;

    private final PagamentoService pagamentos = mock(PagamentoService.class);
    private final NotificacaoMercadoPagoRepository eventos = mock(NotificacaoMercadoPagoRepository.class);
    private final Clock relogio = mock(Clock.class);
    private final TransactionTemplate transacao = mock(TransactionTemplate.class);
    private final WebhookMercadoPagoInbox inbox = new WebhookMercadoPagoInbox(eventos, pagamentos, relogio, transacao);
    private final PagamentoService.OrderDaInbox pix = new PagamentoService.OrderDaInbox(ORDER_ID, false, Map.of(), AGORA, null);
    private final PagamentoService.OrderDaInbox cartao = new PagamentoService.OrderDaInbox(ORDER_ID, true, Map.of(), AGORA, null);
    private MockMvc mvc;

    @BeforeEach
    void configurar() {
        quando(AGORA);
        doAnswer(chamada -> {
            chamada.<Consumer<TransactionStatus>>getArgument(0).accept(mock(TransactionStatus.class));
            return null;
        }).when(transacao).executeWithoutResult(any());
        when(pagamentos.consultarOrderDaInbox(ORDER_ID, false)).thenReturn(pix);
        when(pagamentos.consultarOrderDaInbox(ORDER_ID, true)).thenReturn(cartao);
        var controller = new MercadoPagoWebhookController(inbox);
        ReflectionTestUtils.setField(controller, "webhookSecret", SEGREDO);
        ReflectionTestUtils.setField(controller, "webhookSecretCartao", SEGREDO);
        mvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    void webhookValidoPersisteAntesDeProcessar() throws Exception {
        enviar("req-valida", SEGREDO, false, false).andExpect(status().isOk());
        var captor = ArgumentCaptor.forClass(NotificacaoMercadoPago.class);
        verify(eventos).saveAndFlush(captor.capture());
        verifyNoInteractions(pagamentos, transacao);
        var evento = captor.getValue();
        assertEquals(ORDER_ID, evento.getOrderId());
        assertNotNull(evento.getRecebidaEm());
        assertEquals("order.processed", evento.getTipo());
        disponibilizar(evento, 0);

        inbox.processarPendentes();

        var ordem = inOrder(eventos, pagamentos);
        ordem.verify(eventos).saveAndFlush(evento);
        ordem.verify(eventos).adquirir(ID_INBOX, 0, AGORA, AGORA.plusMinutes(5));
        ordem.verify(pagamentos).consultarOrderDaInbox(ORDER_ID, false);
        ordem.verify(eventos).registrarResultado(ID_INBOX, 1, "CONCLUIDO", null);
        ordem.verify(pagamentos).aplicarOrderDaInbox(pix);
    }

    @Test
    void colisaoNoInsertESelecaoDuplicadaNaoRepetemProcessamento() throws Exception {
        when(eventos.existsByNotificacaoId(anyString())).thenReturn(false, false, true);
        when(eventos.saveAndFlush(any(NotificacaoMercadoPago.class)))
                .thenAnswer(chamada -> chamada.getArgument(0))
                .thenThrow(new DataIntegrityViolationException("chave duplicada"));

        enviar("req-1", SEGREDO, false, true).andExpect(status().isOk());
        enviar("req-2", SEGREDO, false, true).andExpect(status().isOk());

        var captor = ArgumentCaptor.forClass(NotificacaoMercadoPago.class);
        verify(eventos, times(2)).saveAndFlush(captor.capture());
        assertEquals(captor.getAllValues().getFirst().getNotificacaoId(), captor.getValue().getNotificacaoId());
        disponibilizar(captor.getValue(), 0);
        when(eventos.adquirir(ID_INBOX, 0, AGORA, AGORA.plusMinutes(5))).thenReturn(1, 0);
        inbox.processarPendentes();
        inbox.processarPendentes();

        verify(pagamentos).aplicarOrderDaInbox(pix);
        verify(eventos).registrarResultado(ID_INBOX, 1, "CONCLUIDO", null);
    }

    @Test
    void assinaturaInvalidaNaoPersisteNemProcessa() throws Exception {
        enviar("req-invalida", "segredo-errado", false, true).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/webhooks/mercado-pago").contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"payment\",\"action\":\"payment.created\"}"))
                .andExpect(status().isOk());

        verifyNoInteractions(eventos, pagamentos);
    }

    @Test
    void falhaTemporariaVoltaParaAFilaERecupera() throws Exception {
        enviar("req-timeout", SEGREDO, false, true).andExpect(status().isOk());
        var evento = eventoSalvo();
        disponibilizar(evento, 0);
        when(pagamentos.consultarOrderDaInbox(ORDER_ID, false))
                .thenThrow(new ResourceAccessException("timeout")).thenReturn(pix);

        inbox.processarPendentes();

        LocalDateTime proxima = AGORA.plusSeconds(30);
        verify(eventos).registrarResultado(ID_INBOX, 1, "PENDENTE", proxima);
        quando(proxima);
        disponibilizar(evento, 1);
        // Um novo consumidor pode assumir a tentativa persistida após a falha.
        var consumidor = new WebhookMercadoPagoInbox(eventos, pagamentos, relogio, transacao);
        var aindaAtiva = new PagamentoService.OrderDaInbox(ORDER_ID, false,
                Map.of("status", "processing"), proxima, null);
        when(pagamentos.consultarOrderDaInbox(ORDER_ID, false)).thenReturn(aindaAtiva, pix);
        consumidor.processarPendentes();
        LocalDateTime reconciliacao = proxima.plusSeconds(60);
        verify(eventos).registrarResultado(ID_INBOX, 2, "PENDENTE", reconciliacao);
        quando(reconciliacao);
        disponibilizar(evento, 2);
        consumidor.processarPendentes();

        verify(pagamentos, times(3)).consultarOrderDaInbox(ORDER_ID, false);
        verify(pagamentos).aplicarOrderDaInbox(pix);
        verify(eventos).registrarResultado(ID_INBOX, 3, "CONCLUIDO", null);
    }

    @Test
    void orderRecebidaAntesDoVinculoFicaNaInboxAtePoderSerConciliada() throws Exception {
        enviar("req-antecipada", SEGREDO, true, true).andExpect(status().isOk());
        var evento = eventoSalvo();
        assertTrue(evento.isCheckoutPro());
        disponibilizar(evento, 0);
        doThrow(new ResponseStatusException(HttpStatus.NOT_FOUND)).doNothing()
                .when(pagamentos).aplicarOrderDaInbox(cartao);

        inbox.processarPendentes();

        LocalDateTime proxima = AGORA.plusSeconds(30);
        verify(eventos).registrarResultado(ID_INBOX, 1, "PENDENTE", proxima);
        quando(proxima);
        disponibilizar(evento, 1);
        inbox.processarPendentes();

        verify(eventos).saveAndFlush(evento);
        verify(pagamentos, times(2)).aplicarOrderDaInbox(cartao);
        verify(eventos).registrarResultado(ID_INBOX, 2, "CONCLUIDO", null);
    }

    private NotificacaoMercadoPago evento(long id) {
        var n = new NotificacaoMercadoPago("evento-" + id,ORDER_ID,"order","PIX",AGORA);
        ReflectionTestUtils.setField(n,"id",id);
        return n;
    }

    @Test void falhaNaRecuperacaoNaoImpedeFilaNormal() {
        disponibilizar(evento(ID_INBOX),0);
        when(eventos.encerrarInterrompidasSemTentativas(AGORA,10)).thenThrow(new IllegalStateException());
        inbox.processarPendentes();
        verify(pagamentos).aplicarOrderDaInbox(pix);
    }

    @Test void falhaAoAdquirirNaoInterrompeProximoEvento() {
        disponibilizar(evento(ID_INBOX),0);
        when(eventos.buscarDisponiveis(eq(AGORA),any())).thenReturn(List.of(evento(41L),evento(ID_INBOX)));
        when(eventos.adquirir(41L,0,AGORA,AGORA.plusMinutes(5))).thenThrow(new IllegalStateException());
        inbox.processarPendentes();
        verify(pagamentos).aplicarOrderDaInbox(pix);
    }

    @Test void falhaAoReagendarNaoInterrompeProximoEvento() {
        disponibilizar(evento(ID_INBOX),0);
        when(eventos.buscarDisponiveis(eq(AGORA),any())).thenReturn(List.of(evento(41L),evento(ID_INBOX)));
        when(eventos.adquirir(41L,0,AGORA,AGORA.plusMinutes(5))).thenReturn(1);
        when(pagamentos.consultarOrderDaInbox(ORDER_ID,false)).thenThrow(new ResourceAccessException("timeout")).thenReturn(pix);
        when(eventos.registrarResultado(41L,1,"PENDENTE",AGORA.plusSeconds(30))).thenThrow(new IllegalStateException());
        inbox.processarPendentes();
        verify(pagamentos).aplicarOrderDaInbox(pix);
    }

    @Test void ultimaTentativaNaoReagenda() {
        disponibilizar(evento(ID_INBOX),9);
        when(pagamentos.consultarOrderDaInbox(ORDER_ID,false)).thenThrow(new ResourceAccessException("timeout"));
        inbox.processarPendentes();
        verify(eventos).registrarResultado(ID_INBOX,10,"FALHA_FINAL",null);
    }

    private NotificacaoMercadoPago eventoSalvo() {
        var captor = ArgumentCaptor.forClass(NotificacaoMercadoPago.class);
        verify(eventos).saveAndFlush(captor.capture());
        return captor.getValue();
    }

    private void disponibilizar(NotificacaoMercadoPago evento, int tentativas) {
        ReflectionTestUtils.setField(evento, "id", ID_INBOX);
        ReflectionTestUtils.setField(evento, "tentativas", tentativas);
        LocalDateTime agora = LocalDateTime.ofInstant(relogio.instant(), ZoneOffset.UTC);
        when(eventos.buscarDisponiveis(eq(agora), any())).thenReturn(List.of(evento));
        when(eventos.adquirir(ID_INBOX, tentativas, agora, agora.plusMinutes(5))).thenReturn(1);
        when(eventos.registrarResultado(ID_INBOX, tentativas + 1, "CONCLUIDO", null)).thenReturn(1);
    }

    private void quando(LocalDateTime instante) {
        when(relogio.instant()).thenReturn(instante.toInstant(ZoneOffset.UTC));
    }

    private ResultActions enviar(String requestId, String segredo, boolean checkoutPro, boolean milissegundos) throws Exception {
        long atual = System.currentTimeMillis();
        String ts = String.valueOf(milissegundos ? atual : atual / 1000);
        String manifesto = "id:" + ORDER_ID.toLowerCase(java.util.Locale.ROOT) + ";request-id:" + requestId + ";ts:" + ts + ";";
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(segredo.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String assinatura = "ts=" + ts + ",v1=" + HexFormat.of().formatHex(mac.doFinal(manifesto.getBytes(StandardCharsets.UTF_8)));
        String caminho = "/api/webhooks/mercado-pago" + (checkoutPro ? "/cartao" : "");
        return mvc.perform(post(caminho)
                .param("data.id", ORDER_ID)
                .header("x-request-id", requestId)
                .header("x-signature", assinatura)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"type":"order","action":"order.processed","id":1729,"data":{"id":"%s"}}
                        """.formatted(ORDER_ID)));
    }
}
