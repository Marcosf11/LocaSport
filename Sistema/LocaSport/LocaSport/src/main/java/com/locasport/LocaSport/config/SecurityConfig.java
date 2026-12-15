package com.locasport.LocaSport.config;

import java.util.Arrays;
import java.util.Base64;
import java.util.List;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.web.util.WebUtils;
import org.springframework.security.web.header.writers.DelegatingRequestMatcherHeaderWriter;
import org.springframework.security.web.header.writers.StaticHeadersWriter;

import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

@Configuration
public class SecurityConfig {

    public static final String COOKIE_SESSAO = "__Host-locasport-session";

    static final PathPatternRequestMatcher LOGIN_WEB = PathPatternRequestMatcher.withDefaults().matcher("/auth/web/login");
    static final PathPatternRequestMatcher LOGIN_BEARER = PathPatternRequestMatcher.withDefaults().matcher("/auth/login");
    private static final PathPatternRequestMatcher TOKEN_CSRF = PathPatternRequestMatcher.withDefaults().matcher("/auth/csrf");

    @Value("${jwt.secret}")
    private String jwtSecret;

    @Bean
    public SecretKey jwtSecretKey() {
        if (jwtSecret == null || jwtSecret.isBlank()) {
            throw new IllegalStateException(
                    "A variável JWT_SECRET não foi configurada.");
        }

        byte[] chave;

        try {
            chave = Base64.getDecoder().decode(jwtSecret);
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException(
                    "JWT_SECRET deve estar codificada em Base64.", e);
        }

        if (chave.length != 32) {
            throw new IllegalStateException(
                    "JWT_SECRET deve representar exatamente 32 bytes.");
        }

        return new SecretKeySpec(chave, "HmacSHA256");
    }

    @Bean
    public JwtEncoder jwtEncoder(SecretKey jwtSecretKey) {
        return new NimbusJwtEncoder(
                new ImmutableSecret<>(jwtSecretKey));
    }

    @Bean
    public JwtDecoder jwtDecoder(SecretKey jwtSecretKey) {
        return NimbusJwtDecoder
                .withSecretKey(jwtSecretKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${app.cors.allowed-origins:${APP_CORS_ALLOWED_ORIGINS:"
                    + "http://localhost:5173,"
                    + "https://locasport-admin-ghcxfxhpg8cybsa2.southafricanorth-01.azurewebsites.net}}")
            String origensPermitidas) {

        CorsConfiguration configuracao = new CorsConfiguration();

        configuracao.setAllowedOrigins(
                Arrays.stream(origensPermitidas.split(","))
                        .map(String::trim)
                        .filter(origem -> !origem.isEmpty() && !origem.contains("*"))
                        .toList());

        configuracao.setAllowedMethods(
                List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));

        configuracao.setAllowedHeaders(List.of("*"));
        configuracao.setExposedHeaders(List.of("Retry-After"));
        configuracao.setAllowCredentials(false);
        configuracao.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource origem =
                new UrlBasedCorsConfigurationSource();

        origem.registerCorsConfiguration("/**", configuracao);

        return origem;
    }

    private static boolean rotaWebhookMercadoPago(
            jakarta.servlet.http.HttpServletRequest request) {

        String caminho = request.getRequestURI()
                .substring(request.getContextPath().length());

        return switch (caminho) {
            case "/api/webhooks/mercado-pago",
                 "/api/webhooks/mercado-pago/",
                 "/api/webhooks/mercado-pago/cartao" -> true;
            default -> false;
        };
    }

    // Cadeia exclusiva do webhook Mercado Pago.
    // Não exige JWT. A assinatura HMAC é validada no controller.
    @Bean
    @Order(1)
    public SecurityFilterChain webhookSecurityFilterChain(
            HttpSecurity http) throws Exception {

        http
                .securityMatcher(SecurityConfig::rotaWebhookMercadoPago)

                .csrf(csrf -> csrf.disable())

                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                .authorizeHttpRequests(auth -> auth
                        .anyRequest().permitAll());

        return http.build();
    }

    // Cadeia principal: não processa o endpoint do webhook.
    @Bean
    @Order(2)
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            UsuarioAtivoFilter usuarioAtivoFilter,
            LoginRateLimitFilter loginRateLimitFilter,
            @Value("${LOCASPORT_IMAGE_REVISION:}") String imageRevision) throws Exception {

        if (imageRevision.matches("[0-9a-f]{40}-[0-9]+-[0-9]+")) {
            http.headers(headers -> headers.addHeaderWriter(
                    new DelegatingRequestMatcherHeaderWriter(
                            request -> "GET".equals(request.getMethod())
                                    && request.getRequestURI().equals(request.getContextPath() + "/actuator/health"),
                            new StaticHeadersWriter("X-LocaSport-Revision", imageRevision))));
        }

        var csrfTokens = new CookieCsrfTokenRepository();
        csrfTokens.setCookieName("__Host-locasport-csrf");
        csrfTokens.setHeaderName("X-CSRF-TOKEN");
        csrfTokens.setCookieCustomizer(cookie -> cookie.secure(true).httpOnly(true).path("/").sameSite("Lax"));
        // O Resource Server ignora CSRF quando o resolvedor encontra um token.
        // A decisão aqui depende do cookie e da rota, antes de resolver a credencial.
        var csrfSessao = new CsrfFilter(csrfTokens);
        csrfSessao.setRequireCsrfProtectionMatcher(request -> CsrfFilter.DEFAULT_CSRF_MATCHER.matches(request)
                && (LOGIN_WEB.matches(request) || WebUtils.getCookie(request, COOKIE_SESSAO) != null));
        var bearer = new DefaultBearerTokenResolver();

        http
                .securityMatcher(request -> !rotaWebhookMercadoPago(request))

                .cors(Customizer.withDefaults())

                .csrf(csrf -> csrf.disable())
                .addFilterAt(csrfSessao, CsrfFilter.class)

                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                .authorizeHttpRequests(auth -> auth

                        .requestMatchers(HttpMethod.OPTIONS, "/**")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/auth/csrf")
                        .permitAll()

                        .requestMatchers(
                                HttpMethod.POST,
                                "/auth/login",
                                "/auth/web/login",
                                "/usuarios",
                                "/api/usuarios",
                                "/api/usuarios/admin-setup")
                        .permitAll()

                        .requestMatchers(
                                "/swagger-ui.html",
                                "/swagger-ui/**",
                                "/v3/api-docs",
                                "/v3/api-docs/**")
                        .permitAll()

                        // Endpoint inicial da aplicação
                        .requestMatchers(HttpMethod.GET, "/")
                        .permitAll()

                        // Health check utilizado pelo CI/CD
                        .requestMatchers(HttpMethod.GET, "/actuator/health")
                        .permitAll()

                        // Demais endpoints exigem autenticação
                        .anyRequest().authenticated())

                .oauth2ResourceServer(oauth2 ->
                        oauth2.bearerTokenResolver(request -> {
                            if (TOKEN_CSRF.matches(request) || LOGIN_WEB.matches(request)
                                    || LOGIN_BEARER.matches(request)) {
                                return null;
                            }
                            var cookie = WebUtils.getCookie(request, COOKIE_SESSAO);
                            return cookie == null ? bearer.resolve(request) : cookie.getValue();
                        }).jwt(Customizer.withDefaults()))

                .addFilterBefore(
                        loginRateLimitFilter,
                        BearerTokenAuthenticationFilter.class)

                .addFilterAfter(
                        usuarioAtivoFilter,
                        BearerTokenAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public FilterRegistrationBean<LoginRateLimitFilter>
    loginRateLimitFilterRegistration(
            LoginRateLimitFilter filter) {

        FilterRegistrationBean<LoginRateLimitFilter> registration =
                new FilterRegistrationBean<>(filter);

        registration.setEnabled(false);

        return registration;
    }
}
