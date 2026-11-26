package com.locasport.LocaSport;

import com.locasport.LocaSport.Service.JwtService;
import com.locasport.LocaSport.Service.ProtecaoDadosService;
import com.locasport.LocaSport.Service.UsuarioService;
import com.locasport.LocaSport.dto.AlterarSenhaRequest;
import com.locasport.LocaSport.model.LogUsuario;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.model.UsuarioStatus;
import com.locasport.LocaSport.repository.LogUsuarioRepository;
import com.locasport.LocaSport.repository.UsuarioRepository;
import com.locasport.LocaSport.repository.UsuarioStatusRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

import com.locasport.LocaSport.config.HorarioLocaSport;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class UsuarioSenhaTest {
    private static final String ATUAL = "Atual!123";
    private static final String NOVA = "Nova!1234";

    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final LogUsuarioRepository logs = mock(LogUsuarioRepository.class);
    private final ProtecaoDadosService protecao = new ProtecaoDadosService();
    private final UsuarioService service = new UsuarioService(
            usuarios, logs, protecao, mock(UsuarioStatusRepository.class));

    @Test
    void trocaSenhaRevogaTokensERegistraAuditoria() {
        Usuario conta = contaAtiva();
        Jwt antigo = token(0L);
        assertTrue(JwtService.sessaoAtual(antigo, conta));
        assertTrue(JwtService.sessaoAtual(token(null), conta));
        when(logs.save(any(LogUsuario.class))).thenAnswer(invocacao -> invocacao.getArgument(0));

        service.alterarSenha(antigo, new AlterarSenhaRequest(ATUAL, NOVA, NOVA));

        assertFalse(protecao.verificarSenha(ATUAL, conta.getSenha()));
        assertTrue(protecao.verificarSenha(NOVA, conta.getSenha()));
        assertFalse(JwtService.sessaoAtual(antigo, conta));
        assertFalse(JwtService.sessaoAtual(token(null), conta));
        assertTrue(JwtService.sessaoAtual(token(1L), conta));
        assertEquals(HttpStatus.UNAUTHORIZED, assertThrows(ResponseStatusException.class,
                () -> service.alterarSenha(antigo, new AlterarSenhaRequest(NOVA, ATUAL, ATUAL))).getStatusCode());
        var auditoria = ArgumentCaptor.forClass(LogUsuario.class);
        verify(logs).save(auditoria.capture());
        assertEquals("AlteracaoSenha", auditoria.getValue().getAcao());
        assertEquals(conta, auditoria.getValue().getUsuarioOrigem());
    }

    @Test
    void bloqueiaAposCincoErrosEReiniciaJanelaAoExpirar() {
        Usuario conta = contaAtiva();

        for (int i = 1; i <= 5; i++) {
            var erro = assertThrows(ResponseStatusException.class,
                    () -> service.alterarSenha(token(0L), new AlterarSenhaRequest("incorreta", NOVA, NOVA)));
            assertEquals(i < 5 ? HttpStatus.BAD_REQUEST : HttpStatus.TOO_MANY_REQUESTS, erro.getStatusCode());
        }
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, assertThrows(ResponseStatusException.class,
                () -> service.alterarSenha(token(0L), new AlterarSenhaRequest(ATUAL, NOVA, NOVA))).getStatusCode());

        conta.registrarTentativasTrocaSenha(5, HorarioLocaSport.agoraUtc().minusMinutes(1));
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> service.alterarSenha(token(0L), new AlterarSenhaRequest("incorreta", NOVA, NOVA))).getStatusCode());
        assertEquals(1, conta.getTentativasTrocaSenha());
        assertEquals(0, conta.getVersaoSessao());
        verifyNoInteractions(logs);
    }

    @Test
    void rejeitaConfirmacaoDiferenteSenhaFracaESenhaIgual() {
        contaAtiva();
        assertThrows(IllegalArgumentException.class,
                () -> service.alterarSenha(token(0L), new AlterarSenhaRequest(ATUAL, NOVA, ATUAL)));
        assertThrows(IllegalArgumentException.class,
                () -> service.alterarSenha(token(0L), new AlterarSenhaRequest(ATUAL, "fraca", "fraca")));
        assertThrows(IllegalArgumentException.class,
                () -> service.alterarSenha(token(0L), new AlterarSenhaRequest(ATUAL, ATUAL, ATUAL)));
        verifyNoInteractions(logs);
    }

    @Test
    void rejeitaSenhaNaAtualizacaoGenerica() {
        Usuario dados = new Usuario();
        dados.setSenha(NOVA);

        assertThrows(IllegalArgumentException.class, () -> service.atualizar(1L, dados, new Usuario()));
        verifyNoInteractions(usuarios, logs);
    }

    private Usuario contaAtiva() {
        Usuario conta = new Usuario();
        conta.setId(1L);
        conta.setSenha(protecao.hashSenha(ATUAL));
        UsuarioStatus status = new UsuarioStatus();
        status.setDescricao("Ativo");
        conta.setStatus(status);
        when(usuarios.buscarPorIdComBloqueio(1L)).thenReturn(Optional.of(conta));
        return conta;
    }

    private static Jwt token(Long versao) {
        var builder = Jwt.withTokenValue("teste").header("alg", "HS256").subject("1");
        if (versao != null) builder.claim("versaoSessao", versao);
        return builder.build();
    }
}
