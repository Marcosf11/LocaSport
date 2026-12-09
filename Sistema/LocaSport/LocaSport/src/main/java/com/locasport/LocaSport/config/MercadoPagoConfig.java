
package com.locasport.LocaSport.config;

import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Configuration
public class MercadoPagoConfig {

    private static final String API = "https://api.mercadopago.com";

    @Value("${mercadopago.access-token:}")
    private String accessToken;

    @Bean
    public RestClient mercadoPagoRestClient() {
        var http = new SimpleClientHttpRequestFactory();
        http.setConnectTimeout(5_000);
        http.setReadTimeout(10_000);
        RestClient.Builder cliente = RestClient.builder().baseUrl(API).requestFactory(http);
        RestClient contas = cliente.build();
        return cliente
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken.trim())
                .requestInterceptor((request, body, execution) -> {
                    String autorizacao = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
                    validarContaDeTeste(contas, autorizacao);
                    return execution.execute(request, body);
                })
                .build();
    }

    static void validarContaDeTeste(RestClient contas, String autorizacao) {
        if (autorizacao == null || !autorizacao.startsWith("Bearer ") || autorizacao.substring(7).isBlank()) {
            throw new RestClientException("Configure uma credencial de teste do Mercado Pago.");
        }

        Map<?, ?> conta = contas.get()
                .uri("/users/me")
                .header(HttpHeaders.AUTHORIZATION, autorizacao)
                .retrieve()
                .body(Map.class);
        if (conta == null || !(conta.get("tags") instanceof List<?> tags) || !tags.contains("test_user")) {
            throw new RestClientException("O Mercado Pago deve usar uma conta vendedora de teste.");
        }
    }
}
