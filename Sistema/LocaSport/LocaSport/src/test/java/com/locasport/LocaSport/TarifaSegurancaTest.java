package com.locasport.LocaSport;

import com.locasport.LocaSport.Service.JwtService;
import com.locasport.LocaSport.Service.TarifaService;
import com.locasport.LocaSport.config.LoginRateLimitFilter;
import com.locasport.LocaSport.config.SecurityConfig;
import com.locasport.LocaSport.config.UsuarioAtivoFilter;
import com.locasport.LocaSport.controller.TarifaController;
import com.locasport.LocaSport.controller.AgendaExceptionHandler;
import com.locasport.LocaSport.model.Arena;
import com.locasport.LocaSport.model.DiaSemana;
import com.locasport.LocaSport.model.Quadra;
import com.locasport.LocaSport.model.Tarifa;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.model.UsuarioStatus;
import com.locasport.LocaSport.repository.LogTarifaRepository;
import com.locasport.LocaSport.repository.QuadraRepository;
import com.locasport.LocaSport.repository.TarifaRepository;
import com.locasport.LocaSport.repository.UsuarioRepository;
import jakarta.servlet.Filter;
import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitWebConfig(TarifaSegurancaTest.Config.class)
@TestPropertySource(properties = "jwt.secret=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=")
class TarifaSegurancaTest {

    @Configuration
    @EnableWebMvc
    @EnableWebSecurity
    @Import({SecurityConfig.class, UsuarioAtivoFilter.class, LoginRateLimitFilter.class,
            JwtService.class, TarifaController.class, TarifaService.class, AgendaExceptionHandler.class})
    static class Config {
        @Bean UsuarioRepository usuarios() { return mock(UsuarioRepository.class); }
        @Bean QuadraRepository quadras() { return mock(QuadraRepository.class); }
        @Bean TarifaRepository tarifas() { return mock(TarifaRepository.class); }
        @Bean LogTarifaRepository logs() { return mock(LogTarifaRepository.class); }
    }

    enum Escrita {
        CRIAR, ALTERAR, EXCLUIR
    }

    @Autowired WebApplicationContext contexto;
    @Autowired @Qualifier("springSecurityFilterChain") Filter seguranca;
    @Autowired JwtService jwt;
    @Autowired UsuarioRepository usuarios;
    @Autowired QuadraRepository quadras;
    @Autowired TarifaRepository tarifas;
    @Autowired LogTarifaRepository logs;

    private MockMvc mvc;
    private Usuario administrador;
    private Usuario outroAdministrador;
    private Usuario cliente;
    private Quadra propria;
    private Quadra outraPropria;
    private Quadra deTerceiro;
    private Tarifa tarifa;

    @BeforeEach
    void preparar() {
        reset(usuarios, quadras, tarifas, logs);
        mvc = MockMvcBuilders.webAppContextSetup(contexto).addFilters(seguranca).build();
        administrador = usuario(1L, "Administrador");
        outroAdministrador = usuario(2L, "Administrador");
        cliente = usuario(3L, "Cliente");
        propria = quadra(10L, administrador);
        outraPropria = quadra(11L, administrador);
        deTerceiro = quadra(20L, outroAdministrador);
        tarifa = new Tarifa();
        tarifa.setId(50L);
        tarifa.setQuadra(propria);
        tarifa.setValor(new BigDecimal("80.00"));
        tarifa.setHora_Inicio(LocalTime.of(9, 0));
        tarifa.setHoraFim(LocalTime.of(11, 0));
        tarifa.setDiaSemana(DiaSemana.SEGUNDA_FEIRA);
        when(tarifas.findById(50L)).thenReturn(Optional.of(tarifa));
        when(tarifas.buscarQuadraId(50L)).thenReturn(Optional.of(10L));
        when(tarifas.save(any(Tarifa.class))).thenAnswer(chamada -> chamada.getArgument(0));
    }

    @ParameterizedTest
    @EnumSource(Escrita.class)
    void exigeAutenticacaoValida(Escrita operacao) throws Exception {
        mvc.perform(escrita(operacao, 1L, 10L)).andExpect(status().isUnauthorized());
        mvc.perform(escrita(operacao, 1L, 10L).header("Authorization", "Bearer invalido"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(usuarios, quadras, tarifas, logs);
    }

    @ParameterizedTest
    @EnumSource(Escrita.class)
    void clienteNaoGanhaPermissaoPeloIdDaUrl(Escrita operacao) throws Exception {
        mvc.perform(autenticar(escrita(operacao, 1L, 10L), cliente)).andExpect(status().isForbidden());
        verifyNoInteractions(quadras, tarifas, logs);
    }

    @ParameterizedTest
    @EnumSource(Escrita.class)
    void administradorNaoPodeGravarEmRecursoDeTerceiros(Escrita operacao) throws Exception {
        mvc.perform(autenticar(escrita(operacao, 1L, 10L), outroAdministrador))
                .andExpect(status().isForbidden());
        assertSemAlteracao();
    }

    @ParameterizedTest
    @EnumSource(Escrita.class)
    void escritaSemUsuarioNaUrlMantemAutorizacaoEAutorDoToken(Escrita operacao) throws Exception {
        mvc.perform(escritaAtual(operacao)).andExpect(status().isUnauthorized());
        mvc.perform(autenticar(escritaAtual(operacao), cliente)).andExpect(status().isForbidden());
        mvc.perform(autenticar(escritaAtual(operacao), outroAdministrador)).andExpect(status().isForbidden());
        assertSemAlteracao();
        mvc.perform(autenticar(escritaAtual(operacao), administrador)).andExpect(switch (operacao) {
            case CRIAR -> status().isCreated();
            case ALTERAR -> status().isOk();
            case EXCLUIR -> status().isNoContent();
        });
        verify(logs).save(argThat(log -> log.getUsuario() == administrador));
    }

    private MockHttpServletRequestBuilder escritaAtual(Escrita operacao) {
        if (operacao == Escrita.EXCLUIR) return delete("/tarifas/50");
        return (operacao == Escrita.CRIAR ? post("/tarifas") : put("/tarifas/50"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(corpoTarifa("SEGUNDA_FEIRA", "09:00", "11:00", "80", 10));
    }

    @Test
    void rejeitaDestinoAlheioAntesDeAlterarEntidadeGerenciada() throws Exception {
        mvc.perform(autenticar(escrita(Escrita.ALTERAR, 1L, 20L), administrador))
                .andExpect(status().isForbidden());
        assertSemAlteracao();
    }

    @Test
    void tarifaDescartaCamposInternosEDevolveApenasReferencia() throws Exception {
        mvc.perform(autenticar(escrita(Escrita.CRIAR, 1, 10).content("""
                {"id":9,"flAtivo":false,"diaSemana":"SEGUNDA_FEIRA","Hora_Inicio":"09:00",
                 "HoraFim":"11:00","Valor":120.00,"quadra":{"id":10,"arena":{"id":55}}}
                """), administrador))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.quadra.id").value(10))
                .andExpect(jsonPath("$.quadra.arena").doesNotExist())
                .andExpect(jsonPath("$.flAtivo").doesNotExist());
        verify(tarifas).save(argThat(t -> t.isFlAtivo() && t.getId() == null && t.getQuadra() == propria));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "24", "invalida"})
    void duracaoInvalidaDevolveProblema400(String duracao) throws Exception {
        mvc.perform(autenticar(get("/tarifas/quadra/10/horarios")
                .param("diaSemana", "SEGUNDA_FEIRA").param("duracaoHoras", duracao), cliente))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").isNotEmpty());
        verifyNoInteractions(tarifas);
    }

    @Test
    void leituraMantemChavesDoRelatorio() throws Exception {
        when(tarifas.findByQuadraIdAndFlAtivoTrue(10L)).thenReturn(List.of(tarifa));
        mvc.perform(autenticar(get("/tarifas/quadra/10"), administrador))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].diaSemana").value("SEGUNDA_FEIRA"))
                .andExpect(jsonPath("$[0].Hora_Inicio").value("09:00:00"))
                .andExpect(jsonPath("$[0].HoraFim").value("11:00:00"))
                .andExpect(jsonPath("$[0].Valor").value(80))
                .andExpect(jsonPath("$[0].quadra.length()").value(1));
    }

    @Test
    void criaEmQuadraPropriaEIgnoraIdDaTarifaNoCorpo() throws Exception {
        mvc.perform(autenticar(escrita(Escrita.CRIAR, 2L, 10L), administrador))
                .andExpect(status().isCreated());
        verify(tarifas).save(argThat(nova -> nova.getId() == null && nova.getQuadra() == propria));
        verify(logs).save(argThat(log -> log.getUsuario() == administrador));
    }

    @Test
    void moveEntreQuadrasPropriasERegistraAutorDoJwt() throws Exception {
        mvc.perform(autenticar(escrita(Escrita.ALTERAR, 2L, 11L), administrador))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(50))
                .andExpect(jsonPath("$.quadra.id").value(11))
                .andExpect(jsonPath("$.quadra.arena").doesNotExist());
        assertSame(outraPropria, tarifa.getQuadra());
        assertEquals(new BigDecimal("120.00"), tarifa.getValor());
        verify(tarifas).save(tarifa);
        verify(logs).save(argThat(log -> log.getUsuario() == administrador));
    }

    @Test
    void desativaTarifaPropriaSemExclusaoFisica() throws Exception {
        mvc.perform(autenticar(escrita(Escrita.EXCLUIR, 2L, 10L), administrador))
                .andExpect(status().isNoContent());
        assertFalse(tarifa.isFlAtivo());
        verify(tarifas).save(tarifa);
        verify(tarifas, never()).delete(any(Tarifa.class));
        verify(logs).save(argThat(log -> log.getUsuario() == administrador));
    }

    @Test
    void devolve404ParaTarifaOuQuadraInexistente() throws Exception {
        mvc.perform(autenticar(delete("/tarifas/99/usuario/1"), administrador))
                .andExpect(status().isNotFound());
        mvc.perform(autenticar(escrita(Escrita.CRIAR, 1L, 99L), administrador))
                .andExpect(status().isNotFound());
        assertSemAlteracao();
    }

    @Test
    void clientePodeConsultarPrecosEDisponibilidadePorDia() throws Exception {
        when(tarifas.findByQuadraIdAndFlAtivoTrue(10L)).thenReturn(List.of(tarifa));
        when(tarifas.findByQuadraIdAndDiaSemanaAndFlAtivoTrue(10L, DiaSemana.SEGUNDA_FEIRA))
                .thenReturn(List.of(tarifa));
        mvc.perform(autenticar(get("/tarifas/quadra/10"), cliente))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].Valor").value(80));
        mvc.perform(autenticar(get("/tarifas/quadra/10/dia/SEGUNDA_FEIRA"), cliente))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].Valor").value(80));
        mvc.perform(autenticar(get("/tarifas/quadra/10/horarios")
                        .param("diaSemana", "SEGUNDA_FEIRA").param("duracaoHoras", "1"), cliente))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        verify(tarifas, never()).save(any(Tarifa.class));
        verifyNoInteractions(logs);
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "0", "-1", "0.001", "1e36"})
    void rejeitaValorInvalidoNoPostENoPut(String valor) throws Exception {
        String corpo = corpoTarifa("SEGUNDA_FEIRA", "10:00", "11:00", valor, 10);
        mvc.perform(autenticar(escrita(Escrita.CRIAR, 1, 10).content(corpo), administrador))
                .andExpect(status().isBadRequest());
        mvc.perform(autenticar(escrita(Escrita.ALTERAR, 1, 10).content(corpo), administrador))
                .andExpect(status().isBadRequest());
        assertSemAlteracao();
    }

    @Test
    void rejeitaCamposAusentesEOrdemInvalidaNoPostENoPut() throws Exception {
        for (String corpo : List.of(
                corpoTarifa(null, "10:00", "11:00", "80", 10),
                corpoTarifa("SEGUNDA_FEIRA", null, "11:00", "80", 10),
                corpoTarifa("SEGUNDA_FEIRA", "10:00", null, "80", 10),
                corpoTarifa("SEGUNDA_FEIRA", "10:00:00.1", "11:00", "80", 10),
                corpoTarifa("SEGUNDA_FEIRA", "10:00", "10:00", "80", 10),
                corpoTarifa("SEGUNDA_FEIRA", "22:00", "02:00", "80", 10))) {
            mvc.perform(autenticar(escrita(Escrita.CRIAR, 1, 10).content(corpo), administrador))
                    .andExpect(status().isBadRequest());
            mvc.perform(autenticar(escrita(Escrita.ALTERAR, 1, 10).content(corpo), administrador))
                    .andExpect(status().isBadRequest());
        }
        assertSemAlteracao();
    }

    @Test
    void verificaConflitoNoDestinoDepoisDosLocksEIgnoraOProprioId() throws Exception {
        var inicio = LocalTime.of(10, 0);
        var fim = LocalTime.of(11, 0);
        var dia = DiaSemana.SEGUNDA_FEIRA;
        when(tarifas.existeSobreposicao(10L, dia, inicio, fim, null)).thenReturn(true);
        when(tarifas.existeSobreposicao(11L, dia, inicio, fim, 50L)).thenReturn(true);
        mvc.perform(autenticar(escrita(Escrita.CRIAR, 1, 10)
                .content(corpoTarifa(dia.name(), "10:00", "11:00", "80", 10)), administrador))
                .andExpect(status().isConflict());
        mvc.perform(autenticar(escrita(Escrita.ALTERAR, 1, 11)
                .content(corpoTarifa(dia.name(), "10:00", "11:00", "80", 11)), administrador))
                .andExpect(status().isConflict());
        var ordem = inOrder(tarifas, quadras);
        ordem.verify(tarifas).buscarQuadraId(50L);
        ordem.verify(quadras).buscarPorIdComBloqueio(10L);
        ordem.verify(quadras).buscarPorIdComBloqueio(11L);
        ordem.verify(tarifas).findById(50L);
        ordem.verify(tarifas).existeSobreposicao(11L, dia, inicio, fim, 50L);
        assertSemAlteracao();
    }

    @Test
    void consultaNoturnaTerminaEIgnoraFaixasInvalidas() throws Exception {
        tarifa.setHora_Inicio(LocalTime.of(22, 0));
        tarifa.setHoraFim(LocalTime.of(23, 59));
        var incompleta = new Tarifa();
        incompleta.setDiaSemana(DiaSemana.SEGUNDA_FEIRA);
        when(tarifas.findByQuadraIdAndDiaSemanaAndFlAtivoTrue(10L, DiaSemana.SEGUNDA_FEIRA))
                .thenReturn(List.of(tarifa, incompleta));
        assertTimeoutPreemptively(java.time.Duration.ofSeconds(3), () ->
                mvc.perform(autenticar(get("/tarifas/quadra/10/horarios")
                                .param("diaSemana", "SEGUNDA_FEIRA").param("duracaoHoras", "1"), cliente))
                        .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                        .andExpect(jsonPath("$[0]").value("22:00:00")));
    }

    @Test
    void consultaOmiteHorarioCobertoPorDuasTarifasLegadasMesmoEmGradesDiferentes() throws Exception {
        tarifa.setHora_Inicio(LocalTime.of(8, 0));
        tarifa.setHoraFim(LocalTime.of(11, 0));
        var sobreposta = new Tarifa();
        sobreposta.setDiaSemana(DiaSemana.SEGUNDA_FEIRA);
        sobreposta.setHora_Inicio(LocalTime.of(8, 30));
        sobreposta.setHoraFim(LocalTime.of(10, 15));
        sobreposta.setValor(new BigDecimal("90.00"));
        when(tarifas.findByQuadraIdAndDiaSemanaAndFlAtivoTrue(10L, DiaSemana.SEGUNDA_FEIRA))
                .thenReturn(List.of(tarifa, sobreposta));

        mvc.perform(autenticar(get("/tarifas/quadra/10/horarios")
                        .param("diaSemana", "SEGUNDA_FEIRA").param("duracaoHoras", "1"), cliente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0]").value("08:00:00"))
                .andExpect(jsonPath("$[1]").value("10:00:00"));
    }

    private String corpoTarifa(String dia, String inicio, String fim, String valor, long quadraId) {
        return """
                {"diaSemana":%s,"Hora_Inicio":%s,"HoraFim":%s,"Valor":%s,"quadra":{"id":%d}}
                """.formatted(jsonTexto(dia), jsonTexto(inicio), jsonTexto(fim), valor, quadraId);
    }

    private String jsonTexto(String texto) {
        return texto == null ? "null" : "\"" + texto + "\"";
    }

    private void assertSemAlteracao() {
        assertSame(propria, tarifa.getQuadra());
        assertEquals(new BigDecimal("80.00"), tarifa.getValor());
        assertTrue(tarifa.isFlAtivo());
        verify(tarifas, never()).save(any(Tarifa.class));
        verifyNoInteractions(logs);
    }

    private Usuario usuario(long id, String perfil) {
        Usuario usuario = new Usuario();
        usuario.setId(id);
        usuario.setPerfil(perfil);
        UsuarioStatus ativo = new UsuarioStatus();
        ativo.setDescricao("Ativo");
        usuario.setStatus(ativo);
        when(usuarios.findById(id)).thenReturn(Optional.of(usuario));
        return usuario;
    }

    private Quadra quadra(long id, Usuario dono) {
        Arena arena = new Arena();
        arena.setAdministrador(dono);
        Quadra quadra = new Quadra();
        quadra.setId(id);
        quadra.setArena(arena);
        when(quadras.findById(id)).thenReturn(Optional.of(quadra));
        when(quadras.buscarPorIdComBloqueio(id)).thenReturn(Optional.of(quadra));
        return quadra;
    }

    private MockHttpServletRequestBuilder autenticar(MockHttpServletRequestBuilder requisicao, Usuario usuario) {
        return requisicao.header("Authorization", "Bearer " + jwt.gerarToken(usuario));
    }

    private MockHttpServletRequestBuilder escrita(Escrita operacao, long usuarioUrl, long quadraId) {
        if (operacao == Escrita.EXCLUIR) {
            return delete("/tarifas/50/usuario/{usuarioId}", usuarioUrl);
        }
        String caminho = operacao == Escrita.CRIAR ? "/tarifas/usuario/{usuarioId}" : "/tarifas/50/usuario/{usuarioId}";
        HttpMethod metodo = operacao == Escrita.CRIAR ? HttpMethod.POST : HttpMethod.PUT;
        return request(metodo, caminho, usuarioUrl)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"id":50,"diaSemana":"SEGUNDA_FEIRA","Hora_Inicio":"09:00",
                         "HoraFim":"11:00","Valor":120.00,"quadra":{"id":%d}}
                        """.formatted(quadraId));
    }
}
