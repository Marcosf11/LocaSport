package com.locasport.LocaSport;

import com.locasport.LocaSport.Service.*;
import com.locasport.LocaSport.config.AdministradorInicializador;
import com.locasport.LocaSport.config.LoginRateLimitFilter;
import com.locasport.LocaSport.controller.*;
import com.locasport.LocaSport.model.*;
import com.locasport.LocaSport.repository.*;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.mock.web.*;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.*;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SegurancaP21Test {
    final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    final UsuarioService contas = new UsuarioService(usuarios, mock(LogUsuarioRepository.class),
            mock(ProtecaoDadosService.class), mock(UsuarioStatusRepository.class));
    final PlatformTransactionManager manager = mock(PlatformTransactionManager.class);
    final InicializacaoService init = new InicializacaoService(manager, usuarios);
    final Jwt jwt = Jwt.withTokenValue("teste").header("alg", "HS256").subject("1")
            .claim("perfil", "Administrador").build();
    final LoginRateLimitFilter limite = new LoginRateLimitFilter();

    @AfterEach void fechar() { limite.encerrarAgendador(); }

    Usuario conta(String perfil) {
        Usuario u = new Usuario();
        u.setId(1L);
        u.setPerfil(perfil);
        when(usuarios.findById(1L)).thenReturn(Optional.of(u));
        return u;
    }

    @Test void bootstrapDesativadoPorPadrao() {
        try (var contexto = new AnnotationConfigApplicationContext(AdministradorInicializador.class)) {
            assertTrue(contexto.getBeansOfType(AdministradorInicializador.class).isEmpty());
        }
    }

    @Test void superAdminExistenteImpedeNovoBootstrap() {
        when(usuarios.existsByPerfilIgnoreCase("SuperAdmin")).thenReturn(true);
        contas.criarAdministradorInicial(new Usuario());
        verify(usuarios, never()).save(any());
    }

    @Test void cadastroComumDescartaPerfilEId() {
        Usuario u = conta("Administrador");
        u.setSenha("curta");
        assertThrows(IllegalArgumentException.class, () -> contas.salvar(u, null));
        assertNull(u.getId());
        assertEquals("Cliente", u.getPerfil());
    }

    @Test void perfilDoBancoPrevaleceSobreTokenNosDoisStatus() {
        conta("Cliente");
        var pagamentos = mock(PagamentoStatusRepository.class);
        var reservas = mock(ReservaStatusRepository.class);
        assertEquals(403, assertThrows(ResponseStatusException.class, () ->
                new PagamentoStatusController(pagamentos, init).cadastrarPadroes(jwt)).getStatusCode().value());
        assertEquals(403, assertThrows(ResponseStatusException.class, () ->
                new ReservaStatusController(reservas, init).cadastrarPadroes(jwt)).getStatusCode().value());
        verifyNoInteractions(pagamentos, reservas);
    }

    @Test void superAdminPodeInicializarSomenteStatusAusentes() {
        conta("SuperAdmin");
        var repo = mock(ReservaStatusRepository.class);
        when(repo.findByDescricaoIgnoreCase("Pendente")).thenReturn(Optional.of(new ReservaStatus()));
        new ReservaStatusController(repo, init).cadastrarPadroes(jwt);
        verify(repo, times(3)).save(any());
    }

    @Test void statusJaExistentesNaoSaoDuplicados() {
        conta("SuperAdmin");
        var repo = mock(PagamentoStatusRepository.class);
        when(repo.findByDescricaoIgnoreCase(anyString())).thenReturn(Optional.of(new PagamentoStatus()));
        new PagamentoStatusController(repo, init).cadastrarPadroes(jwt);
        verify(repo, never()).save(any());
    }

    @Test void administradorNaoGerenciaStatusGlobais() {
        conta("Administrador");
        assertThrows(ResponseStatusException.class, () -> init.comoAdministrador(jwt, () -> true));
    }

    @Test void conflitoRepeteTransacaoSerializavelCompleta() {
        var n = new AtomicInteger();
        var tx = mock(TransactionStatus.class);
        when(manager.getTransaction(any())).thenReturn(tx);
        init.executar(() -> {
            if (n.incrementAndGet() == 1) throw new CannotAcquireLockException("conflito");
            return true;
        });
        verify(manager, times(2)).getTransaction(argThat(d ->
                d.getIsolationLevel() == TransactionDefinition.ISOLATION_SERIALIZABLE));
        verify(manager).rollback(tx);
        verify(manager).commit(tx);
    }

    @Test void conflitoPersistenteInterrompeAposTresTentativas() {
        assertThrows(CannotAcquireLockException.class, () -> init.executar(() -> {
            throw new CannotAcquireLockException("conflito");
        }));
        verify(manager, times(3)).getTransaction(any());
    }

    @Test void administradorNaoAlteraOutraConta() {
        var admin = conta("Administrador");
        when(usuarios.buscarPorIdComBloqueio(2L)).thenReturn(Optional.of(new Usuario()));
        assertThrows(IllegalStateException.class, () -> contas.atualizar(2L, new Usuario(), admin));
        verify(usuarios, never()).save(any());
    }

    @Test void clienteNaoAlteraPerfilNemStatus() {
        var cliente = conta("Cliente");
        when(usuarios.buscarPorIdComBloqueio(1L)).thenReturn(Optional.of(cliente));
        var dados = new Usuario();
        dados.setPerfil("Administrador");
        assertThrows(IllegalStateException.class, () -> contas.atualizar(1L, dados, cliente));
        dados.setPerfil(null);
        dados.setStatus(new UsuarioStatus());
        assertThrows(IllegalStateException.class, () -> contas.atualizar(1L, dados, cliente));
    }

    @Test void arenaCriadaComIdNovoEAdministradorAutenticado() {
        Arena arena = new Arena();
        arena.setId(90L);
        var status = new ArenaStatus();
        status.setId(1L);
        status.setDescricao("Ativa");
        arena.setStatus(status);
        var estados = mock(ArenaStatusRepository.class);
        when(estados.findById(1L)).thenReturn(Optional.of(status));
        var repo = mock(ArenaRepository.class);
        when(repo.save(arena)).thenReturn(arena);
        var admin = conta("Administrador");
        new ArenaService(mock(LogArenaRepository.class), repo, estados).salvar(arena, admin);
        assertNull(arena.getId());
        assertSame(admin, arena.getAdministrador());
    }

    @Test void quadraUsaArenaPersistidaEIgnoraIdRecebido() {
        var arenas = mock(ArenaRepository.class);
        var quadras = mock(QuadraRepository.class);
        var estados = mock(QuadraStatusRepository.class);
        var service = new QuadraService(quadras, mock(LogQuadraRepository.class), arenas, estados, null, null);
        Usuario admin = conta("Administrador");
        var arena = new Arena();
        arena.setId(2L);
        arena.setAdministrador(new Usuario());
        when(arenas.findById(2L)).thenReturn(Optional.of(arena));
        var q = new Quadra();
        q.setDescricao("Teste");
        q.setId(44L);
        var recebida = new Arena();
        recebida.setId(2L);
        recebida.setAdministrador(admin);
        q.setArena(recebida);
        assertThrows(IllegalArgumentException.class, () -> service.salvar(q, admin));
        verifyNoInteractions(quadras);
        arena.setAdministrador(admin);
        var ativo = new QuadraStatus();
        ativo.setDescricao(QuadraStatus.Tipo.ATIVA.getDescricao());
        when(estados.findAll()).thenReturn(java.util.List.of(ativo));
        when(quadras.save(q)).thenReturn(q);
        service.salvar(q, admin);
        assertNull(q.getId());
        assertSame(arena, q.getArena());
    }

    @Test void clienteNaoCriaArena() {
        var repo = mock(ArenaRepository.class);
        var service = new ArenaService(null, repo, null);
        assertThrows(IllegalArgumentException.class, () -> service.salvar(new Arena(), conta("Cliente")));
        verifyNoInteractions(repo);
    }

    MockHttpServletResponse post(String rota, String ip) throws Exception {
        var req = new MockHttpServletRequest("POST", rota);
        req.setRemoteAddr(ip);
        var res = new MockHttpServletResponse();
        limite.doFilter(req, res, new MockFilterChain());
        return res;
    }

    @Test void cadastroTemLimiteEInformaEspera() throws Exception {
        for (int i=0; i<10; i++) assertEquals(200, post("/api/usuarios", "a").getStatus());
        var resposta = post("/api/usuarios", "a");
        assertEquals(429, resposta.getStatus());
        assertNotNull(resposta.getHeader("Retry-After"));
        assertEquals(200, post("/api/usuarios", "b").getStatus());
    }

    @Test void loginCompartilhaCotaWebMobileSeparadaDoCadastro() throws Exception {
        for (int i=0; i<10; i++) post("/auth/login", "a");
        assertEquals(429, post("/auth/web/login", "a").getStatus());
        assertEquals(200, post("/api/usuarios", "a").getStatus());
    }

    @Test void webhookFicaForaDaCota() throws Exception {
        for (int i=0; i<12; i++) assertEquals(200, post("/api/webhooks/mercado-pago", "a").getStatus());
    }
}
