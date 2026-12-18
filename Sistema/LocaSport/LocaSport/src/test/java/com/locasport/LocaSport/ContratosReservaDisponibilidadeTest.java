package com.locasport.LocaSport;

import com.locasport.LocaSport.dto.ProximaReservaResponse;
import com.locasport.LocaSport.Service.*;
import com.locasport.LocaSport.controller.DisponibilidadeController;
import com.locasport.LocaSport.controller.ReservaController;
import com.locasport.LocaSport.model.*;
import com.locasport.LocaSport.repository.*;
import jakarta.servlet.Filter;
import java.math.BigDecimal;
import com.locasport.LocaSport.dto.ReservasPorDiaResponse;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitWebConfig(ContratosReservaDisponibilidadeTest.Config.class)
@TestPropertySource(properties = "jwt.secret=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=")
class ContratosReservaDisponibilidadeTest {
    @Configuration
    @Import({TarifaSegurancaTest.Config.class, ReservaController.class, DisponibilidadeController.class,
            DisponibilidadeService.class})
    static class Config {
        @Bean AgendaPainelService agenda() { return mock(AgendaPainelService.class); }
        @Bean CancelamentoService cancelamentos() { return mock(CancelamentoService.class); }
        @Bean FaixaQuadraService faixas() { return mock(FaixaQuadraService.class); }
        @Bean DisponibilidadeRepository horarios() { return mock(DisponibilidadeRepository.class); }
        @Bean LogDisponibilidadeRepository logsHorarios() { return mock(LogDisponibilidadeRepository.class); }
    }

    @Autowired WebApplicationContext contexto;
    @Autowired @Qualifier("springSecurityFilterChain") Filter seguranca;
    @Autowired JwtService jwt;
    @Autowired UsuarioRepository usuarios;
    @MockitoBean ReservaService reservas;
    @Autowired CancelamentoService cancelamentos;
    @Autowired DisponibilidadeRepository horarios;
    @Autowired QuadraRepository quadras;
    private MockMvc mvc;
    private Usuario cliente, admin;
    private final Quadra quadra = new Quadra();

    @BeforeEach void preparar() {
        reset(usuarios, reservas, horarios, quadras, cancelamentos);
        mvc = MockMvcBuilders.webAppContextSetup(contexto).addFilters(seguranca).build();
        cliente = usuario(1L, "Cliente");
        admin = usuario(2L, "Administrador");
        Arena arena = new Arena();
        arena.setAdministrador(admin);
        quadra.setId(10L);
        quadra.setDescricao("Central");
        quadra.setArena(arena);
        when(quadras.buscarPorIdComBloqueio(10L)).thenReturn(Optional.of(quadra));
    }

    private Usuario usuario(Long id, String perfil) {
        Usuario u = new Usuario();
        u.setId(id);
        u.setPerfil(perfil);
        u.setNome("Teste");
        u.setEmail("teste@example.invalid");
        u.setTelefone("11999999999");
        var ativo = new UsuarioStatus();
        ativo.setDescricao("Ativo");
        u.setStatus(ativo);
        when(usuarios.findById(id)).thenReturn(Optional.of(u));
        return u;
    }

    private String token(Usuario u) { return "Bearer " + jwt.gerarToken(u); }

    private static final String RESERVA = """
            {"data":"2030-01-02","Hora_Inicio":"09:00","Hora_Fim":"11:00","quadra":{"id":10}}
            """;
    private static final String DISPONIBILIDADE = """
            {"Dia_semana":"SEGUNDA_FEIRA","Hora_Inicio":"09:00","HoraFim":"11:00","disponivel":true,"quadra":{"id":10}}
            """;

    @Test void rejeitaReservaAntesDeChamarServico() throws Exception {
        for (String corpo : List.of("{}", RESERVA.replace("2030", "2001"), RESERVA.replace("11:00", "08:00"),
                RESERVA.replace("10}", "0}"))) {
            mvc.perform(post("/reservas").header("Authorization", token(cliente)).accept(MediaType.APPLICATION_JSON)
                    .contentType(MediaType.APPLICATION_JSON).content(corpo))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.detail").isNotEmpty());
        }
        verifyNoInteractions(reservas);
    }

    @Test void respostaDeConflitoNaoDependeDaMensagem() throws Exception {
        when(reservas.criar(any(), same(cliente), org.mockito.ArgumentMatchers.isNull())).thenThrow(new ConflitoAgendaException("SEGREDO"));
        mvc.perform(post("/reservas").header("Authorization", token(cliente))
                .contentType(MediaType.APPLICATION_JSON).content(RESERVA))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.status").value(409))
                .andExpect(content().string(not(containsString("SEGREDO"))));
    }

    @Test void falhaInesperadaNaoExpoeDetalhes() throws Exception {
        when(reservas.criar(any(), same(cliente), org.mockito.ArgumentMatchers.isNull())).thenThrow(new IllegalStateException("SEGREDO"));
        mvc.perform(post("/reservas").header("Authorization", token(cliente))
                .contentType(MediaType.APPLICATION_JSON).content(RESERVA))
                .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.trace").doesNotExist()).andExpect(jsonPath("$.exception").doesNotExist())
                .andExpect(content().string(not(containsString("SEGREDO"))));
    }

    @Test void jsonInvalidoNaoDevolveEntrada() throws Exception {
        mvc.perform(post("/reservas").header("Authorization", token(cliente))
                .contentType(MediaType.APPLICATION_JSON).content(RESERVA.replace("09:00", "SEGREDO")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400))
                .andExpect(content().string(not(containsString("SEGREDO"))));
    }

    @Test void validaDisponibilidadeAntesDeBloquearQuadra() throws Exception {
        for (String corpo : List.of(DISPONIBILIDADE.replace("SEGUNDA_FEIRA", "dia"),
                DISPONIBILIDADE.replace("11:00", "09:00"), DISPONIBILIDADE.replace("true", "null"),
                DISPONIBILIDADE.replace("{\"id\":10}", "null"))) {
            mvc.perform(post("/disponibilidades").header("Authorization", token(admin))
                    .contentType(MediaType.APPLICATION_JSON).content(corpo))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
        }
        verifyNoInteractions(quadras, horarios);
    }

    @Test void atualizacaoSemQuadraMantemOrigemERecursoAusenteRetorna404() throws Exception {
        mvc.perform(put("/disponibilidades/99").header("Authorization", token(admin))
                .contentType(MediaType.APPLICATION_JSON).content(DISPONIBILIDADE.replace("{\"id\":10}", "null")))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.status").value(404));
        verify(horarios).buscarQuadraId(99L);
    }

    @Test void disponibilidadeInativaGeraConflito() throws Exception {
        Disponibilidade d = new Disponibilidade();
        d.setQuadra(quadra);
        d.setFlAtivo(false);
        when(horarios.buscarQuadraId(99L)).thenReturn(Optional.of(10L));
        when(horarios.findById(99L)).thenReturn(Optional.of(d));
        mvc.perform(delete("/disponibilidades/99").header("Authorization", token(admin)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.status").value(409));
        verify(horarios, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"[]", "[null]", "[{}]", "[{\"diaSemana\":\"SABADO\",\"inicio\":\"09:00\",\"fim\":\"08:00\",\"valor\":10}]"})
    void validaFaixasEDevolveTextoAoPainel(String corpo) throws Exception {
        mvc.perform(post("/quadras/10/faixas").header("Authorization", token(admin))
                .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isBadRequest()).andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_PLAIN));
    }

    @Test void contratoDoMobileMantemCamposCalculados() throws Exception {
        when(reservas.criar(any(), same(cliente), org.mockito.ArgumentMatchers.isNull())).thenAnswer(i -> {
            Reserva r = i.getArgument(0);
            r.setId(50L);
            r.setUsuario(cliente);
            r.setValor(new BigDecimal("85.00"));
            r.setDataExpiracao(LocalDateTime.parse("2030-01-01T12:30:00"));
            var status = new ReservaStatus();
            status.setDescricao("Pendente");
            r.setStatus(status);
            return r;
        });
        mvc.perform(post("/reservas").header("Authorization", token(cliente))
                .contentType(MediaType.APPLICATION_JSON).content("""
                {"data":"2030-01-02","Hora_Inicio":"09:00:00","Hora_Fim":"11:00:00","quadra":{"id":10}}
                """)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(50)).andExpect(jsonPath("$.quadra.id").value(10))
                .andExpect(jsonPath("$.Hora_Inicio").value("09:00:00"))
                .andExpect(jsonPath("$.Hora_Fim").value("11:00:00"))
                .andExpect(jsonPath("$.data").value("2030-01-02"))
                .andExpect(jsonPath("$.valor").value(85))
                .andExpect(jsonPath("$.status.descricao").value("Pendente"))
                .andExpect(jsonPath("$.dataExpiracao").exists())
                .andExpect(jsonPath("$.usuario").doesNotExist());
    }

    @Test void reservaDescartaDadosControladosPeloServidor() throws Exception {
        when(reservas.criar(any(), same(cliente), org.mockito.ArgumentMatchers.isNull())).thenAnswer(i -> i.getArgument(0));
        mvc.perform(post("/reservas").header("Authorization", token(cliente))
                .contentType(MediaType.APPLICATION_JSON).content("""
                {"data":"2030-01-02","Hora_Inicio":"09:00","Hora_Fim":"11:00","quadra":{"id":10,"arena":{"id":3}},
                 "usuario":{"id":2},"id":90,"valor":1,"status":{"id":1},"status_Pagamento":true,
                 "taxa_Cancelamento":30,"dataExpiracao":"2030-01-01T12:30:00"}
                """)).andExpect(status().isCreated());
        verify(reservas).criar(argThat(r -> r.getUsuario() == null && r.getId() == null
                && r.getStatus() == null && r.getValor() == null && r.getDataExpiracao() == null
                && r.getTaxa_Cancelamento() == null && !r.isStatus_Pagamento()
                && r.getQuadra().getArena() == null), same(cliente), org.mockito.ArgumentMatchers.isNull());
    }

    @Test void proximasReservasOmitemContatosEArena() throws Exception {
        var r = new ProximaReservaResponse(1L, LocalDate.of(2030,1,7), java.time.LocalTime.NOON,
                java.time.LocalTime.of(13,0), cliente.getId(), cliente.getNome(), quadra.getId(),
                quadra.getDescricao(), 1L, "Confirmada");
        when(reservas.buscarProximasReservas(2L, org.springframework.data.domain.PageRequest.of(0, 25))).thenReturn(List.of(r));
        mvc.perform(get("/reservas/dashboard/proximas").header("Authorization", token(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].usuario.nome").value("Teste"))
                .andExpect(jsonPath("$[0].usuario.length()").value(1))
                .andExpect(jsonPath("$[0].quadra.descricao").value("Central"))
                .andExpect(jsonPath("$[0].quadra.arena").doesNotExist());
    }

    @Test void resumoSemanalUsaCamposNomeados() throws Exception {
        when(reservas.contarReservasPorDiaNaSemana(2L)).thenReturn(List.of(
                new ReservasPorDiaResponse(LocalDate.of(2030, 1, 7), 3)));
        mvc.perform(get("/reservas/dashboard/semana/por-dia").header("Authorization", token(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].data").value("2030-01-07"))
                .andExpect(jsonPath("$[0].quantidade").value(3));
    }

    @Test void resumoSemanalLegadoMantemOrdemEFormato() throws Exception {
        when(reservas.contarReservasPorDiaNaSemana(2L)).thenReturn(List.of(
                new ReservasPorDiaResponse(LocalDate.of(2030, 1, 7), 3)));
        mvc.perform(get("/reservas/dashboard/semana").header("Authorization", token(admin)))
                .andExpect(status().isOk()).andExpect(content().string("[[\"2030-01-07\",3]]"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/reservas/dashboard/semana", "/reservas/dashboard/semana/por-dia"})
    void resumoExigeAdministrador(String rota) throws Exception {
        mvc.perform(get(rota)).andExpect(status().isUnauthorized());
        mvc.perform(get(rota).header("Authorization", token(cliente))).andExpect(status().isForbidden());
        verifyNoInteractions(reservas);
    }

    private static final String CONFIRMACAO = """
            {"motivo":"Mudança de planos","previa":{"permitido":true,"direitoEstorno":false,
             "valorPago":0,"pagamentos":[]}}
            """;

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void cancelamentoPreservaPreviaEIdentidadeDoCliente(boolean legado) throws Exception {
        var pedido = legado ? delete("/reservas/41") : post("/reservas/41/cancelamento");
        mvc.perform(pedido.header("Authorization", token(cliente)).contentType(MediaType.APPLICATION_JSON)
                .content(CONFIRMACAO)).andExpect(status().isNoContent());
        verify(cancelamentos).cancelar(eq(41L), same(cliente), eq(new CancelamentoService.Confirmacao(
                "Mudança de planos", new CancelamentoService.Previa(true, false, BigDecimal.ZERO, List.of()))));
    }

    @Test void cancelamentoExigeAutenticacaoEMotivo() throws Exception {
        for (var pedido : List.of(delete("/reservas/41"), post("/reservas/41/cancelamento"))) {
            mvc.perform(pedido.contentType(MediaType.APPLICATION_JSON).content(CONFIRMACAO))
                    .andExpect(status().isUnauthorized());
            mvc.perform(pedido.header("Authorization", token(cliente)).content("{}"))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(cancelamentos);
    }

    @Test void cancelamentoPreservaConflitoDaPrevia() throws Exception {
        doThrow(new ResponseStatusException(HttpStatus.CONFLICT)).when(cancelamentos)
                .cancelar(eq(41L), same(cliente), any());
        for (var pedido : List.of(delete("/reservas/41"), post("/reservas/41/cancelamento"))) {
            mvc.perform(pedido.header("Authorization", token(cliente)).contentType(MediaType.APPLICATION_JSON)
                    .content(CONFIRMACAO)).andExpect(status().isConflict()).andExpect(jsonPath("$.status").value(409));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"/disponiveis", "/disponibilidades"})
    void consultaUsaAdministradorDoToken(String rota) throws Exception {
        mvc.perform(get(rota)).andExpect(status().isUnauthorized());
        mvc.perform(get(rota).header("Authorization", token(cliente))).andExpect(status().isForbidden());
        var d = new Disponibilidade();
        d.setQuadra(quadra);
        when(horarios.listarDisponiveisPorAdministrador(2L)).thenReturn(List.of(d));
        mvc.perform(get(rota).param("usuarioId", "77").header("Authorization", token(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].quadra.id").value(10))
                .andExpect(jsonPath("$[0].quadra.length()").value(1))
                .andExpect(jsonPath("$[0].flAtivo").doesNotExist());
        verify(horarios).listarDisponiveisPorAdministrador(2L);
    }

    @Test void clienteConsultaHorariosMasNaoListaAdministrativa() throws Exception {
        mvc.perform(get("/disponiveis").header("Authorization", token(cliente))).andExpect(status().isForbidden());
        verifyNoInteractions(horarios);
        mvc.perform(get("/reservas/horarios-disponiveis").param("quadraId", "10").param("data", "2030-01-02")
                .header("Authorization", token(cliente))).andExpect(status().isOk());
    }

    @Test void disponibilidadeMantemChavesEIgnoraControleInterno() throws Exception {
        when(horarios.save(any())).thenAnswer(i -> i.getArgument(0));
        mvc.perform(post("/disponibilidades").header("Authorization", token(admin))
                .contentType(MediaType.APPLICATION_JSON).content("""
                {"id":90,"flAtivo":false,"Dia_semana":"SEGUNDA_FEIRA","Hora_Inicio":"09:00","HoraFim":"11:00",
                 "disponivel":true,"quadra":{"id":10}}
                """)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.Dia_semana").value("SEGUNDA_FEIRA"))
                .andExpect(jsonPath("$.Hora_Inicio").value("09:00:00"))
                .andExpect(jsonPath("$.HoraFim").value("11:00:00"))
                .andExpect(jsonPath("$.flAtivo").doesNotExist());
        verify(horarios).save(argThat(d -> d.getId() == null && d.isFlAtivo() && d.getQuadra() == quadra));
    }
}
