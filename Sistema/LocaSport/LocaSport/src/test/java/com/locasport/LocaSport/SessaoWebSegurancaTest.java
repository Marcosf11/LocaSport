package com.locasport.LocaSport;

import com.locasport.LocaSport.Service.JwtService;
import com.locasport.LocaSport.Service.ProtecaoDadosService;
import com.locasport.LocaSport.Service.UsuarioService;
import com.locasport.LocaSport.config.LoginRateLimitFilter;
import com.locasport.LocaSport.config.SecurityConfig;
import com.locasport.LocaSport.config.UsuarioAtivoFilter;
import com.locasport.LocaSport.controller.AuthController;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.model.UsuarioStatus;
import com.locasport.LocaSport.repository.UsuarioRepository;
import jakarta.servlet.Filter;
import jakarta.servlet.http.Cookie;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import tools.jackson.databind.json.JsonMapper;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitWebConfig(SessaoWebSegurancaTest.Config.class)
@TestPropertySource(properties = "jwt.secret=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=")
class SessaoWebSegurancaTest {
    private static final String COOKIE_CSRF = "__Host-locasport-csrf";
    private static final String CREDENCIAIS = """
            {"cpf":"12345678900","senha":"Senha-de-teste"}
            """;

    @Configuration
    @EnableWebMvc
    @EnableWebSecurity
    @Import({SecurityConfig.class, UsuarioAtivoFilter.class, LoginRateLimitFilter.class,
            JwtService.class, AuthController.class})
    static class Config {
        @Bean UsuarioRepository usuarios() { return mock(UsuarioRepository.class); }
        @Bean ProtecaoDadosService protecao() { return mock(ProtecaoDadosService.class); }
        @Bean UsuarioService usuarioService() { return mock(UsuarioService.class); }
    }

    @Autowired WebApplicationContext contexto;
    @Autowired @Qualifier("springSecurityFilterChain") Filter seguranca;
    @Autowired UsuarioRepository usuarios;
    @Autowired ProtecaoDadosService protecao;
    @Autowired JwtService jwt;

    private final JsonMapper json = new JsonMapper();
    private MockMvc mvc;
    private Usuario administrador;

    @BeforeEach
    void preparar() {
        reset(usuarios, protecao);
        mvc = MockMvcBuilders.webAppContextSetup(contexto).addFilters(seguranca).build();
        administrador = new Usuario();
        administrador.setId(1L);
        administrador.setNome("Admin Teste");
        administrador.setPerfil("Administrador");
        administrador.setSenha("hash-de-teste");
        var status = new UsuarioStatus();
        status.setDescricao("Ativo");
        administrador.setStatus(status);
        when(protecao.gerarIndiceCpf("12345678900")).thenReturn("indice");
        when(protecao.verificarSenha("Senha-de-teste", "hash-de-teste")).thenReturn(true);
        when(usuarios.buscarPorCpfComBloqueio("indice")).thenReturn(Optional.of(administrador));
        when(usuarios.buscarPorIdComBloqueio(1L)).thenReturn(Optional.of(administrador));
        when(usuarios.findById(1L)).thenReturn(Optional.of(administrador));
    }

    @Test
    void superAdminAcessaPainelSemTokenMobile() throws Exception {
        administrador.setPerfil("SuperAdmin");
        Cookie sessao = loginWeb(csrf());
        mvc.perform(get("/auth/me").cookie(sessao)).andExpect(status().isOk())
                .andExpect(jsonPath("$.perfil").value("SuperAdmin"));
        mvc.perform(login("/auth/login")).andExpect(status().isForbidden());
    }

    @Test
    void loginWebEmiteSomenteCookieERecuperaPerfil() throws Exception {
        Cookie sessao = loginWeb(csrf());
        mvc.perform(get("/auth/me").cookie(sessao))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.nome").value("Admin Teste"))
                .andExpect(jsonPath("$.perfil").value("Administrador"))
                .andExpect(jsonPath("$.accessToken").doesNotExist());
        mvc.perform(get("/auth/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void csrfProtegeLoginEEscritasMesmoComAuthorization() throws Exception {
        String bearer = "Bearer " + jwt.gerarToken(administrador);
        mvc.perform(login("/auth/web/login").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isForbidden());
        mvc.perform(login("/auth/web/login").header("X-CSRF-TOKEN", "forjado"))
                .andExpect(status().isForbidden());
        Cookie sessao = loginWeb(csrf());
        mvc.perform(put("/auth/senha").cookie(sessao).header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isForbidden());
        mvc.perform(post("/auth/logout").cookie(sessao).header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isForbidden());
        mvc.perform(get("/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + sessao.getValue()))
                .andExpect(status().isUnauthorized());
        assertEquals(0L, administrador.getVersaoSessao());
    }

    @Test
    void logoutRevogaCookieETokenMobileDaMesmaConta() throws Exception {
        Csrf csrf = csrf();
        Cookie sessao = loginWeb(csrf);
        String bearer = "Bearer " + jwt.gerarToken(administrador);
        mvc.perform(proteger(post("/auth/logout"), csrf).cookie(sessao))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")))
                .andExpect(jsonPath("$.mensagem").value("Todas as sessões foram encerradas."));
        assertEquals(1L, administrador.getVersaoSessao());
        mvc.perform(get("/auth/me").cookie(sessao)).andExpect(status().isUnauthorized());
        mvc.perform(get("/auth/me").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loginLegadoMantemBearerSemCookieEWebhookContinuaIsolado() throws Exception {
        administrador.setPerfil("Cliente");
        mvc.perform(proteger(login("/auth/web/login"), csrf())).andExpect(status().isForbidden());
        ResultActions login = mvc.perform(login("/auth/login"))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.perfil").value("Cliente"));
        String token = json.readTree(login.andReturn().getResponse().getContentAsByteArray())
                .get("accessToken").asText();
        mvc.perform(get("/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
        mvc.perform(post("/auth/logout").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
        // Sem controller no contexto reduzido, 404 demonstra que a cadeia deixou passar.
        mvc.perform(post("/api/webhooks/mercado-pago").cookie(new Cookie(SecurityConfig.COOKIE_SESSAO, "inválido")))
                .andExpect(status().isNotFound());
    }

    @Test
    void bootstrapHttpNaoEhPublico() throws Exception {
        mvc.perform(post("/api/usuarios/admin-setup")).andExpect(status().isUnauthorized());
    }

    @Test
    void documentacaoDesativadaMesmoComToken() throws Exception {
        for (String rota : new String[]{"/swagger-ui.html", "/swagger-ui/index.html", "/v3/api-docs"}) {
            mvc.perform(get(rota).header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt.gerarToken(administrador)))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void rotasLegadasNaoSaoPublicas() throws Exception {
        mvc.perform(post("/usuarios")).andExpect(status().isUnauthorized());
        mvc.perform(get("/")).andExpect(status().isUnauthorized());
    }

    private MockHttpServletRequestBuilder login(String rota) {
        return post(rota).contentType(MediaType.APPLICATION_JSON).content(CREDENCIAIS);
    }

    private Csrf csrf() throws Exception {
        var resposta = mvc.perform(get("/auth/csrf")).andExpect(status().isOk())
                .andReturn().getResponse();
        return new Csrf(resposta.getCookie(COOKIE_CSRF),
                json.readTree(resposta.getContentAsByteArray()).get("token").asText());
    }

    private MockHttpServletRequestBuilder proteger(MockHttpServletRequestBuilder requisicao, Csrf csrf) {
        return requisicao.cookie(csrf.cookie()).header("X-CSRF-TOKEN", csrf.token());
    }

    private Cookie loginWeb(Csrf csrf) throws Exception {
        return mvc.perform(proteger(login("/auth/web/login"), csrf))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, allOf(containsString("HttpOnly"),
                        containsString("Secure"), containsString("SameSite=Lax"), containsString("Path=/"))))
                .andExpect(jsonPath("$.accessToken").doesNotExist())
                .andReturn().getResponse().getCookie(SecurityConfig.COOKIE_SESSAO);
    }

    private record Csrf(Cookie cookie, String token) {}
}
