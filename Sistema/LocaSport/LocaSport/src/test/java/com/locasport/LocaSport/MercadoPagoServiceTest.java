
package com.locasport.LocaSport;

import com.locasport.LocaSport.Service.MercadoPagoService;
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
