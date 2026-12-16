
package com.locasport.LocaSport.config;

import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.annotation.PreDestroy;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@Component
public class LoginRateLimitFilter extends OncePerRequestFilter {

    private static final int LIMITE_REQUISICOES = 10;
    private static final long JANELA_MILISSEGUNDOS = 60_000;
    private final ScheduledExecutorService agendador = Executors.newSingleThreadScheduledExecutor();

    private final ConcurrentHashMap<String, ControleAcesso> acessos = new ConcurrentHashMap<>();

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain)
            throws ServletException, IOException {

        boolean requisicaoLogin = "POST".equalsIgnoreCase(request.getMethod())
                && (SecurityConfig.LOGIN_BEARER.matches(request)
                || SecurityConfig.LOGIN_WEB.matches(request));

        boolean cadastro = "POST".equals(request.getMethod()) && SecurityConfig.CADASTRO.matches(request);
        if (!requisicaoLogin && !cadastro) {
            filterChain.doFilter(request, response);
            return;
        }

        String ip = (cadastro ? "cadastro:" : "login:") + request.getRemoteAddr();
        long agora = System.currentTimeMillis();

        ControleAcesso controle;

        synchronized (acessos) {
            controle = acessos.computeIfAbsent(
                    ip, chave -> new ControleAcesso(agora));
        }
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

                response.setStatus(429);
                response.setContentType("application/json");
                response.setCharacterEncoding("UTF-8");

                response.getWriter().write(
                        "{\"erro\":\"Limite de tentativas atingido. Tente novamente em instantes.\"}");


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

    private void limparAcessosInativos() {
        long agora = System.currentTimeMillis();

        synchronized (acessos) {
            acessos.forEach((ip, controle) -> {
                synchronized (controle) {

                    boolean inativo = agora - controle.inicioJanela >= 10 * 60_000;

                    if (inativo) {
                        acessos.remove(ip, controle);
                    }
                }
            });
        }
    }

    @PreDestroy
    public void encerrarAgendador() {
        agendador.shutdown();
    }

    public LoginRateLimitFilter() {
        agendador.scheduleAtFixedRate(
                this::limparAcessosInativos,
                1,
                1,
                TimeUnit.MINUTES);
    }
}
