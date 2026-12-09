package com.locasport.LocaSport.config;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class MercadoPagoConfigTest {
    private final RestClient.Builder builder = RestClient.builder().baseUrl("https://api.mercadopago.com");
    private final MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();

    @Test
    void aceitaContaDeTesteIdentificadaPeloProvedor() {
        responderConta("{\"tags\":[\"test_user\"]}");
        assertDoesNotThrow(() -> MercadoPagoConfig.validarContaDeTeste(builder.build(), "Bearer APP_USR-teste"));
        servidor.verify();
    }

    @Test
    void recusaContaSemIdentificacaoDeTesteMesmoComMesmoPrefixo() {
        responderConta("{\"tags\":[\"normal\"]}");
        assertThrows(RestClientException.class,
                () -> MercadoPagoConfig.validarContaDeTeste(builder.build(), "Bearer APP_USR-teste"));
        servidor.verify();
    }

    private void responderConta(String resposta) {
        servidor.expect(requestTo("https://api.mercadopago.com/users/me"))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer APP_USR-teste"))
                .andRespond(withSuccess(resposta, MediaType.APPLICATION_JSON));
    }
}
