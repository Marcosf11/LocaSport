
package com.locasport.LocaSport.config;

import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.Service.JwtService;
import com.locasport.LocaSport.repository.UsuarioRepository;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.WebUtils;

import java.io.IOException;

@Component
public class UsuarioAtivoFilter extends OncePerRequestFilter {

    private final UsuarioRepository usuarioRepository;

    public UsuarioAtivoFilter(UsuarioRepository usuarioRepository) {
        this.usuarioRepository = usuarioRepository;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        Authentication autenticacao =
                SecurityContextHolder.getContext().getAuthentication();

        if (autenticacao instanceof JwtAuthenticationToken jwtAuth
                && autenticacao.isAuthenticated()) {

            Long usuarioId;

            try {
                usuarioId = Long.valueOf(
                        jwtAuth.getToken().getSubject()
                );
            } catch (NumberFormatException e) {
                bloquearAcesso(response);
                return;
            }

            Usuario usuario = usuarioRepository
                    .findById(usuarioId)
                    .orElse(null);

            boolean porCookie = WebUtils.getCookie(request, SecurityConfig.COOKIE_SESSAO) != null;
            if (usuario == null
                    || porCookie != JwtService.sessaoWeb(jwtAuth.getToken())
                    || !JwtService.sessaoAtual(jwtAuth.getToken(), usuario)
                    || usuario.getStatus() == null
                    || !"Ativo".equalsIgnoreCase(
                            usuario.getStatus().getDescricao())) {

                SecurityContextHolder.clearContext();
                bloquearAcesso(response);
                return;
            }
        }

        filterChain.doFilter(request, response);
    }

    private void bloquearAcesso(HttpServletResponse response)
            throws IOException {

        response.setStatus(
                HttpServletResponse.SC_UNAUTHORIZED
        );
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json");

        response.getWriter().write(
                "{\"erro\":\"Acesso não autorizado.\"}"
        );
    }
}
