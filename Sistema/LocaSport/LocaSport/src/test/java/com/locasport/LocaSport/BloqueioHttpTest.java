package com.locasport.LocaSport;

import com.locasport.LocaSport.Service.BloqueioQuadraService;
import com.locasport.LocaSport.controller.BloqueioQuadraController;
import com.locasport.LocaSport.model.*;
import com.locasport.LocaSport.repository.*;
import java.util.Optional;
import java.util.List;
import java.time.LocalTime;
import com.locasport.LocaSport.Service.CancelamentoService;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class BloqueioHttpTest {
    @Test
    void validaFormularioSemExporDetalhesInternos() throws Exception {
        var usuarios = mock(UsuarioRepository.class);
        var quadras = mock(QuadraRepository.class);
        var reservas = mock(ReservaRepository.class);
        var bloqueios = mock(BloqueioQuadraRepository.class);
        var admin = new Usuario();
        admin.setId(1L);
        admin.setPerfil("Administrador");
        var arena = new Arena();
        arena.setAdministrador(admin);
        var quadra = new Quadra();
        quadra.setId(2L);
        quadra.setArena(arena);
        when(usuarios.findById(1L)).thenReturn(Optional.of(admin));
        when(quadras.buscarPorIdComBloqueio(2L)).thenReturn(Optional.of(quadra));
        when(bloqueios.save(any())).thenAnswer(i -> i.getArgument(0));
        var cancelamentos = mock(CancelamentoService.class);
        when(cancelamentos.cancelarPorInterdicao(anyList(), any(), anyString()))
                .thenReturn(new CancelamentoService.Pendencias(1, 0, 0));
        var service = new BloqueioQuadraService(bloqueios, quadras, reservas, mock(LogQuadraRepository.class), cancelamentos);
        var resolver = mock(HandlerMethodArgumentResolver.class);
        when(resolver.supportsParameter(argThat(p -> p.hasParameterAnnotation(AuthenticationPrincipal.class)))).thenReturn(true);
        when(resolver.resolveArgument(any(), any(), any(), any())).thenReturn(
                Jwt.withTokenValue("teste").header("alg", "teste").subject("1").build());
        var mvc = MockMvcBuilders.standaloneSetup(new BloqueioQuadraController(service, usuarios))
                .setCustomArgumentResolvers(resolver).build();
        String body = """
                {"quadra":{"id":2},"data":"2099-01-01","horaInicio":"08:00","horaFim":"22:00","motivo":"Obra"}
                """;
        for (var caso : java.util.Map.of(
                body.replace("08:00", "interno"), "Confira a quadra",
                body.replace("22:00", "08:00"), "posterior",
                body.replace("2099", "2000"), "datas passadas",
                body.replace("Obra", "  "), "motivo").entrySet()) {
            mvc.perform(post("/bloqueios").contentType("application/json").content(caso.getKey()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString(caso.getValue())))
                    .andExpect(jsonPath("$.trace").doesNotExist());
        }
        var afetada = new Reserva();
        afetada.setId(7L);
        afetada.setHora_Inicio(LocalTime.of(7, 30));
        afetada.setHora_Fim(LocalTime.of(9, 0));
        var situacao = new ReservaStatus();
        situacao.setDescricao("Confirmada");
        afetada.setStatus(situacao);
        when(reservas.afetadasComBloqueio(eq(2L), any(), any(), any())).thenReturn(List.of(afetada));
        arena.setAdministrador(new Usuario());
        mvc.perform(post("/bloqueios").contentType("application/json").content(body))
                .andExpect(status().isForbidden());
        verifyNoInteractions(reservas);
        admin.setPerfil("SuperAdmin");
        var previa = mvc.perform(post("/bloqueios").contentType("application/json").content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.reservas[0].id").value(7))
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        var json = new tools.jackson.databind.json.JsonMapper();
        var pedido = (tools.jackson.databind.node.ObjectNode) json.readTree(body);
        pedido.set("reservas", json.readTree(previa).get("reservas"));
        mvc.perform(post("/bloqueios").contentType("application/json").content(pedido.toString()))
                .andExpect(status().isConflict());
        pedido.put("confirmarCancelamento", true);
        afetada.setId(8L);
        mvc.perform(post("/bloqueios").contentType("application/json").content(pedido.toString()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.reservas[0].id").value(8));
        verifyNoInteractions(cancelamentos);
        verify(bloqueios, never()).save(any());
        afetada.setId(7L);
        admin.setPerfil("Administrador");
        arena.setAdministrador(admin);
        mvc.perform(post("/bloqueios").contentType("application/json").content(pedido.toString()))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.canceladas").value(1))
                .andExpect(jsonPath("$.motivo").value("Obra"))
                .andExpect(jsonPath("$.pendencias.estornosSolicitados").value(1));
        verify(cancelamentos).cancelarPorInterdicao(List.of(afetada), admin, "Obra");
        when(bloqueios.existeConflito(any(), any(), any(), any())).thenReturn(true);
        mvc.perform(post("/bloqueios").contentType("application/json").content(pedido.toString()))
                .andExpect(status().isBadRequest());
        verifyNoMoreInteractions(cancelamentos);
        when(bloqueios.existeConflito(any(), any(), any(), any())).thenReturn(false);
        when(reservas.afetadasComBloqueio(eq(2L), any(), any(), any())).thenReturn(List.of());
        mvc.perform(post("/bloqueios").contentType("application/json").content(body))
                .andExpect(status().isCreated());
    }
}