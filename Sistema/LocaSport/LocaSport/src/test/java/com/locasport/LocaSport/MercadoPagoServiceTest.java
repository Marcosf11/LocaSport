
package com.locasport.LocaSport;

import com.locasport.LocaSport.Service.MercadoPagoService;
import java.math.BigDecimal;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

import java.util.Map;


class MercadoPagoServiceTest {

    @Test
    void buscaOrderPixPorReferenciaEConsultaOResultadoCompleto() {
        var builder = RestClient.builder().baseUrl("https://api.mercadopago.com");
        var servidor = MockRestServiceServer.bindTo(builder).build();
        servidor.expect(requestTo(org.hamcrest.Matchers.startsWith("https://api.mercadopago.com/v1/orders?")))
                .andExpect(method(HttpMethod.GET))
                .andExpect(queryParam("external_reference", "locasport-pagamento-10"))
                .andExpect(queryParam("page_size", "2"))
                .andRespond(withSuccess("{\"data\":[{\"id\":\"ORD-10\"}]}", MediaType.APPLICATION_JSON));
        servidor.expect(requestTo("https://api.mercadopago.com/v1/orders/ORD-10"))
                .andRespond(withSuccess("{\"id\":\"ORD-10\",\"status\":\"processed\"}", MediaType.APPLICATION_JSON));

        var recuperada = new MercadoPagoService(builder.build()).buscarOrderPix(10L,
                java.time.LocalDateTime.of(2026, 12, 1, 0, 0)).orElseThrow();

        assertEquals("processed", recuperada.get("status"));
        servidor.verify();
    }

    @Test
    void enviaSomenteOsTiposDeExclusaoDefinidosParaOCheckoutDeCredito() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.mercadopago.com");
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
        servidor.expect(requestTo("https://api.mercadopago.com/v1/orders"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer token-checkout-pro"))
                .andExpect(header("X-Idempotency-Key", org.hamcrest.Matchers.matchesPattern("[0-9a-f-]{36}")))
                .andExpect(content().json("""
                        {"type":"online","processing_mode":"manual","total_amount":"15.00",
                         "external_reference":"locasport-pagamento-10",
                         "items":[{"title":"Taxa de reserva LocaSport","quantity":1,"unit_price":"15.00"}],
                         "config":{"payment_method":{"not_allowed_types":["debit_card","ticket","atm","bank_transfer","account_money","digital_currency","prepaid_card"],
                                                    "max_installments":1}}}
                        """))
                .andExpect(jsonPath("$.config.payment_method.not_allowed_types.length()").value(7))
                .andExpect(jsonPath("$.config.payment_method.not_allowed_ids").doesNotExist())
                .andExpect(jsonPath("$.payer").doesNotExist())
                .andRespond(withSuccess("{\"id\":\"ORD-CARTAO\"}", MediaType.APPLICATION_JSON));

        var resposta = servicoCheckoutPro(builder).criarOrderCartao(
                10L, new BigDecimal("15.00"), Duration.ofMinutes(15));

        assertEquals("ORD-CARTAO", resposta.get("id"));
        servidor.verify();
    }

    @Test
    void informaCodigoSeguroEReferenciaQuandoCheckoutERecusado() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.mercadopago.com");
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
        servidor.expect(requestTo("https://api.mercadopago.com/v1/orders"))
                .andRespond(withBadRequest().contentType(MediaType.APPLICATION_JSON).header("x-request-id", "mp-ref-123")
                        .body("""
                              {"errors":[{"code":"property_value","message":"detalhe privado do provedor",
                                "details":[{"field":"payer.email","value":"cliente@example.com"}]}]}
                              """));

        var falha = assertThrows(MercadoPagoService.CheckoutCartaoException.class,
                () -> servicoCheckoutPro(builder).criarOrderCartao(
                        10L, new BigDecimal("15.00"), Duration.ofMinutes(15)));

        assertTrue(falha.getMessage().contains("MP 400, property_value, campo payer.email, ref. mp-ref-123"));
        assertFalse(falha.getMessage().contains("detalhe privado"));
        assertFalse(falha.getMessage().contains("cliente@example.com"));
        servidor.verify();
    }

    private MercadoPagoService servicoCheckoutPro(RestClient.Builder builder) {
        var service = new MercadoPagoService(builder.defaultHeader("Authorization", "Bearer token-pix").build());
        org.springframework.test.util.ReflectionTestUtils.setField(service, "cartaoAccessToken", "token-checkout-pro");
        return service;
    }

    @Test
    void deveConsultarOrderPorId() {
        RestClient.Builder builder = RestClient.builder()
                .baseUrl("https://api.mercadopago.com");

        MockRestServiceServer servidor =
                MockRestServiceServer.bindTo(builder).build();

        MercadoPagoService service =
                new MercadoPagoService(builder.build());

        servidor.expect(requestTo(
                        "https://api.mercadopago.com/v1/orders/ORDTESTE123"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        """
                        {
                          "id": "ORDTESTE123",
                          "status": "processed",
                          "status_detail": "accredited"
                        }
                        """,
                        MediaType.APPLICATION_JSON));

        Map<?, ?> resultado = service.consultarOrder("ORDTESTE123");

assertEquals("ORDTESTE123", resultado.get("id"));
assertEquals("processed", resultado.get("status"));
assertEquals("accredited", resultado.get("status_detail"));

servidor.verify();
    }
}
