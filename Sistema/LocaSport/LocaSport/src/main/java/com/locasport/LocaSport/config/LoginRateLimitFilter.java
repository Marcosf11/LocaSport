
package com.locasport.LocaSport.config;

import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class LoginRateLimitFilter extends OncePerRequestFilter {

    private static final int LIMITE_REQUISICOES = 10;
    private static final long JANELA_MILISSEGUNDOS = 60_000;

    private final ConcurrentHashMap<String, ControleAcesso> acessos =
            new ConcurrentHashMap<>();

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain)
            throws ServletException, IOException {

        boolean requisicaoLogin =
                "POST".equalsIgnoreCase(request.getMethod())
                && "/auth/login".equals(request.getServletPath());

        if (!requisicaoLogin) {
            filterChain.doFilter(request, response);
            return;
        }

        String ip = request.getRemoteAddr();
        long agora = System.currentTimeMillis();

        ControleAcesso controle = acessos.computeIfAbsent(
                ip, chave -> new ControleAcesso(agora));

        synchronized (controle) {

            if (agora - controle.inicioJanela >= JANELA_MILISSEGUNDOS) {
                controle.inicioJanela = agora;
                controle.requisicoes = 0;
            }

            if (controle.requisicoes >= LIMITE_REQUISICOES) {

                long restante = JANELA_MILISSEGUNDOS
                        - (agora - controle.inicioJanela);

                response.setHeader(
                        "Retry-After",
                        String.valueOf((restante + 999) / 1000));

                response.sendError(
                        HttpServletResponse.SC_TOO_MANY_REQUESTS,
                        "Limite de tentativas de login atingido. Tente novamente em instantes.");

                return;
            }

            controle.requisicoes++;
        }

        filterChain.doFilter(request, response);
    }

    private static class ControleAcesso {
        private long inicioJanela;
        private int requisicoes;

        private ControleAcesso(long inicioJanela) {
            this.inicioJanela = inicioJanela;
            this.requisicoes = 0;
        }
    }
}
