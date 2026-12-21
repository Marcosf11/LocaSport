package com.locasport.LocaSport;

import com.locasport.LocaSport.Service.*;
import com.locasport.LocaSport.model.*;
import com.locasport.LocaSport.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SuperAdminTest {
    final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    final UsuarioStatusRepository estados = mock(UsuarioStatusRepository.class);
    final LogUsuarioRepository logs = mock(LogUsuarioRepository.class);
    final UsuarioService contas = new UsuarioService(usuarios, logs, mock(ProtecaoDadosService.class), estados);
    final Usuario gestor = usuario(1L, "Administrador");
    final Usuario global = usuario(2L, "SuperAdmin");

    Usuario usuario(Long id, String perfil) {
        var u = new Usuario();
        u.setId(id);
        u.setPerfil(perfil);
        return u;
    }

    @Test void administradorNaoPodePromoverASiOuOutroUsuario() {
        var dados = new Usuario();
        dados.setPerfil("SuperAdmin");
        assertThrows(IllegalStateException.class, () -> contas.atualizar(1L, dados, gestor));
        assertThrows(IllegalStateException.class, () -> contas.atualizar(9L, dados, gestor));
        verifyNoInteractions(usuarios);
    }

    @Test void promocaoExigeNovaSessaoParaOPerfilGlobal() {
        var conta = usuario(9L, "Administrador");
        var anterior = Jwt.withTokenValue("anterior").header("alg", "HS256")
                .subject("9").claim("versaoSessao", 0L).build();
        assertTrue(JwtService.sessaoAtual(anterior, conta));
        assertFalse(Autorizacao.global(conta));
        conta.setPerfil("SuperAdmin");
        conta.revogarSessoes();
        assertFalse(JwtService.sessaoAtual(anterior, conta));
        var novo = Jwt.withTokenValue("novo").header("alg", "HS256")
                .subject("9").claim("versaoSessao", 1L).build();
        assertTrue(JwtService.sessaoAtual(novo, conta));
        assertTrue(Autorizacao.painel(conta));
        assertSame(conta, Autorizacao.exigirGlobal(conta));
    }

    @Test void administradorNaoPodeCriarOuGerenciarContas() {
        when(usuarios.findById(1L)).thenReturn(Optional.of(gestor));
        assertThrows(ResponseStatusException.class, () -> contas.salvarAdministrador(new Usuario(), gestor));
        assertThrows(ResponseStatusException.class, () -> contas.gerenciarAdministrador(gestor, 2L, null, false));
        when(usuarios.buscarPorIdComBloqueio(2L)).thenReturn(Optional.of(global));
        assertThrows(ResponseStatusException.class, () -> contas.gerenciarAdministrador(global, 2L, null, false));
        verifyNoInteractions(logs);
    }

    @Test void desativarRevogaSessaoEReativarNaoRestauraToken() {
        when(usuarios.buscarPorIdComBloqueio(1L)).thenReturn(Optional.of(gestor));
        var ativo = new UsuarioStatus();
        ativo.setDescricao("Ativo");
        gestor.setStatus(ativo);
        var inativo = new UsuarioStatus();
        inativo.setDescricao("Inativo");
        when(estados.findByDescricaoIgnoreCase("Inativo")).thenReturn(Optional.of(inativo));
        when(estados.findByDescricaoIgnoreCase("Ativo")).thenReturn(Optional.of(ativo));
        contas.gerenciarAdministrador(global, 1L, null, false);
        assertSame(inativo, gestor.getStatus());
        assertEquals(1, gestor.getVersaoSessao());
        contas.gerenciarAdministrador(global, 1L, null, true);
        assertSame(ativo, gestor.getStatus());
        assertEquals(2, gestor.getVersaoSessao());
        verify(logs, times(2)).save(any());
    }

    @Test void transferenciaPreservaArenaERevogaAcessoAnterior() {
        var arenas = mock(ArenaRepository.class);
        var eventos = mock(LogArenaRepository.class);
        var servico = new ArenaService(eventos, arenas, null);
        var arena = new Arena();
        arena.setAdministrador(gestor);
        var novo = usuario(3L, "Administrador");
        var ativo = new UsuarioStatus();
        ativo.setDescricao("Ativo");
        novo.setStatus(ativo);
        when(arenas.bloquear(4L)).thenReturn(Optional.of(arena));
        assertThrows(ResponseStatusException.class, () -> servico.transferir(4L, gestor, novo, 1L));
        servico.transferir(4L, global, novo, 1L);
        assertFalse(Autorizacao.gerencia(gestor, arena));
        assertTrue(Autorizacao.gerencia(novo, arena));
        assertTrue(Autorizacao.gerencia(global, arena));
        assertThrows(ResponseStatusException.class, () -> servico.transferir(4L, global, novo, 1L));
        verify(eventos).save(any());
    }

    @Test void editarAdministradorMantemPerfilERegistraAutor() {
        when(usuarios.buscarPorIdComBloqueio(1L)).thenReturn(Optional.of(gestor));
        var dados = new com.locasport.LocaSport.dto.MinhaContaRequest("Novo nome", "novo@example.org", null, null);
        contas.gerenciarAdministrador(global, 1L, dados, null);
        assertEquals("Novo nome", gestor.getNome());
        assertEquals("Administrador", gestor.getPerfil());
        verify(logs).save(any());
    }

    @Test void consultasGlobaisNegamAdministradorMesmoComClaimGlobal() {
        var banco = mock(org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate.class);
        var api = new com.locasport.LocaSport.controller.FinanceiroGlobalController(banco, usuarios);
        var jwt = org.springframework.security.oauth2.jwt.Jwt.withTokenValue("teste")
                .header("alg", "HS256").subject("1").claim("perfil", "SuperAdmin").build();
        when(usuarios.findById(1L)).thenReturn(Optional.of(gestor));
        assertThrows(ResponseStatusException.class, () -> api.pagamentos(jwt, null, null, null, null, 0));
        assertThrows(ResponseStatusException.class, () -> api.detalhe(jwt, 1L));
        assertThrows(ResponseStatusException.class, () -> api.dashboard(jwt));
        verifyNoInteractions(banco);
    }
}
