
package com.locasport.LocaSport;

import com.locasport.LocaSport.Service.MercadoPagoService;
import com.locasport.LocaSport.model.MetodoCartao;
import java.math.BigDecimal;
import java.time.Duration;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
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

    @ParameterizedTest
    @EnumSource(MetodoCartao.class)
    void restringeCheckoutAoCartaoSelecionado(MetodoCartao metodo) {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.mercadopago.com");
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
        servidor.expect(requestTo("https://api.mercadopago.com/v1/payment_methods"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        [{"payment_type_id":"credit_card","status":"active"},
                         {"payment_type_id":"debit_card","status":"active"},
                         {"payment_type_id":"digital_wallet","status":"active"},
                         {"id":"pix","payment_type_id":"bank_transfer","status":"active"}]
                        """, MediaType.APPLICATION_JSON));
        String outro = metodo == MetodoCartao.CARTAO_CREDITO ? "debit_card" : "credit_card";
        servidor.expect(requestTo("https://api.mercadopago.com/v1/orders"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-Idempotency-Key", org.hamcrest.Matchers.matchesPattern("[0-9a-f-]{36}")))
                .andExpect(content().json("""
                        {"type":"online","processing_mode":"manual","total_amount":"15.00",
                         "external_reference":"locasport-pagamento-10",
                         "items":[{"title":"Taxa de reserva LocaSport","quantity":1,"unit_price":"15.00"}],
                         "config":{"payment_method":{"not_allowed_types":["account_money","bank_transfer","%s","wallet"],
                                                    "max_installments":1}}}
                        """.formatted(outro)))
                .andExpect(jsonPath("$.config.payment_method.not_allowed_ids").doesNotExist())
                .andExpect(jsonPath("$.payer").doesNotExist())
                .andRespond(withSuccess("{\"id\":\"ORD-CARTAO\"}", MediaType.APPLICATION_JSON));

        var resposta = new MercadoPagoService(builder.build()).criarOrderCartao(
                10L, new BigDecimal("15.00"), metodo, Duration.ofMinutes(15));

        assertEquals("ORD-CARTAO", resposta.get("id"));
        servidor.verify();
    }

    @Test
    void informaCodigoSeguroEReferenciaQuandoCheckoutERecusado() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.mercadopago.com");
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
        servidor.expect(requestTo("https://api.mercadopago.com/v1/payment_methods"))
                .andRespond(withSuccess("""
                        [{"id":"visa","payment_type_id":"credit_card","status":"active"}]
                        """, MediaType.APPLICATION_JSON));
        servidor.expect(requestTo("https://api.mercadopago.com/v1/orders"))
                .andRespond(withBadRequest().contentType(MediaType.APPLICATION_JSON).header("x-request-id", "mp-ref-123")
                        .body("""
                              {"errors":[{"code":"property_value","message":"detalhe privado do provedor",
                                "details":[{"field":"payer.email","value":"cliente@example.com"}]}]}
                              """));

        var falha = assertThrows(MercadoPagoService.CheckoutCartaoException.class,
                () -> new MercadoPagoService(builder.build()).criarOrderCartao(
                        10L, new BigDecimal("15.00"), MetodoCartao.CARTAO_CREDITO,
                        Duration.ofMinutes(15)));

        assertTrue(falha.getMessage().contains("MP 400, property_value, campo payer.email, ref. mp-ref-123"));
        assertFalse(falha.getMessage().contains("detalhe privado"));
        assertFalse(falha.getMessage().contains("cliente@example.com"));
        servidor.verify();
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
