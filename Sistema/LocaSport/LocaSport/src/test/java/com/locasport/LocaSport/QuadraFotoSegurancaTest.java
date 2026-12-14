package com.locasport.LocaSport;

import com.locasport.LocaSport.Service.AzureStorageService;
import com.locasport.LocaSport.Service.CancelamentoService;
import com.locasport.LocaSport.Service.JwtService;
import com.locasport.LocaSport.Service.QuadraService;
import com.locasport.LocaSport.config.LoginRateLimitFilter;
import com.locasport.LocaSport.config.SecurityConfig;
import com.locasport.LocaSport.config.UsuarioAtivoFilter;
import com.locasport.LocaSport.controller.QuadraController;
import com.locasport.LocaSport.model.Arena;
import com.locasport.LocaSport.model.Quadra;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.model.UsuarioStatus;
import com.locasport.LocaSport.repository.ArenaRepository;
import com.locasport.LocaSport.repository.LogQuadraRepository;
import com.locasport.LocaSport.repository.QuadraRepository;
import com.locasport.LocaSport.repository.QuadraStatusRepository;
import com.locasport.LocaSport.repository.ReservaRepository;
import com.locasport.LocaSport.repository.UsuarioRepository;
import jakarta.servlet.Filter;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitWebConfig(QuadraFotoSegurancaTest.Config.class)
@TestPropertySource(properties = "jwt.secret=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=")
class QuadraFotoSegurancaTest {

    @Configuration
    @EnableWebMvc
    @EnableWebSecurity
    @Import({SecurityConfig.class, UsuarioAtivoFilter.class, LoginRateLimitFilter.class,
            JwtService.class, QuadraController.class})
    static class Config {
        @Bean UsuarioRepository usuarios() { return mock(UsuarioRepository.class); }
        @Bean QuadraRepository quadras() { return mock(QuadraRepository.class); }
        @Bean ArenaRepository arenas() { return mock(ArenaRepository.class); }
        @Bean AzureStorageService armazenamento() { return mock(AzureStorageService.class); }

        @Bean
        QuadraService quadraService(QuadraRepository quadras, ArenaRepository arenas) {
            return new QuadraService(quadras, mock(LogQuadraRepository.class), arenas,
                    mock(QuadraStatusRepository.class), mock(ReservaRepository.class),
                    mock(CancelamentoService.class));
        }
    }

    @Autowired WebApplicationContext contexto;
    @Autowired @Qualifier("springSecurityFilterChain") Filter seguranca;
    @Autowired JwtService jwt;
    @Autowired UsuarioRepository usuarios;
    @Autowired QuadraRepository quadras;
    @Autowired ArenaRepository arenas;
    @Autowired AzureStorageService armazenamento;

    private MockMvc mvc;
    private Usuario dono;
    private Quadra quadra;

    @BeforeEach
    void preparar() {
        reset(usuarios, quadras, arenas, armazenamento);
        mvc = MockMvcBuilders.webAppContextSetup(contexto).addFilters(seguranca).build();
        dono = usuario(1L, "Administrador");
        Arena arena = new Arena();
        arena.setId(5L);
        arena.setAdministrador(dono);
        quadra = new Quadra();
        quadra.setId(10L);
        quadra.setArena(arena);
        when(quadras.findById(10L)).thenReturn(Optional.of(quadra));
        when(arenas.findById(5L)).thenReturn(Optional.of(arena));
    }

    @Test
    void administradorDonoPodeEnviarFoto() throws Exception {
        String url = "https://storage.example/foto.png";
        when(armazenamento.enviarImagem(any())).thenReturn(url);
        when(quadras.buscarPorIdComBloqueio(10L)).thenReturn(Optional.of(quadra));
        when(quadras.save(quadra)).thenReturn(quadra);

        mvc.perform(upload().header("Authorization", bearer(dono)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fotoUrl").value(url));

        verify(armazenamento).enviarImagem(any());
        verify(quadras).save(quadra);
    }

    @Test
    void clienteRecebe403SemEnviarFoto() throws Exception {
        Usuario cliente = usuario(2L, "Cliente");
        mvc.perform(upload().header("Authorization", bearer(cliente)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(quadras, armazenamento);
    }

    @Test
    void administradorDeTerceiroRecebe403SemEnviarFoto() throws Exception {
        Usuario terceiro = usuario(3L, "Administrador");
        mvc.perform(upload().header("Authorization", bearer(terceiro)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(armazenamento);
        verify(quadras, never()).save(any());
    }

    @Test
    void semTokenRecebe401SemEnviarFoto() throws Exception {
        mvc.perform(upload()).andExpect(status().isUnauthorized());
        verifyNoInteractions(quadras, armazenamento);
    }

    private MockMultipartHttpServletRequestBuilder upload() {
        return multipart("/quadras/10/foto")
                .file(new MockMultipartFile("arquivo", "foto.png", "image/png", new byte[]{1}));
    }

    private String bearer(Usuario usuario) {
        return "Bearer " + jwt.gerarToken(usuario);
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
}
