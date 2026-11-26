package com.locasport.LocaSport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.locasport.LocaSport.config.HorarioLocaSport;
import java.time.LocalTime;
import java.util.Optional;

import com.locasport.LocaSport.controller.ClienteMobileController;
import com.locasport.LocaSport.model.Avaliacao;
import com.locasport.LocaSport.model.Quadra;
import com.locasport.LocaSport.model.Reserva;
import com.locasport.LocaSport.model.ReservaStatus;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.AvaliacaoRepository;
import com.locasport.LocaSport.repository.FavoritoRepository;
import com.locasport.LocaSport.repository.QuadraRepository;
import com.locasport.LocaSport.repository.PagamentoRepository;
import com.locasport.LocaSport.repository.ReservaRepository;
import com.locasport.LocaSport.repository.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

class ClienteMobileControllerTest {
    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final QuadraRepository quadras = mock(QuadraRepository.class);
    private final FavoritoRepository favoritos = mock(FavoritoRepository.class);
    private final ReservaRepository reservas = mock(ReservaRepository.class);
    private final AvaliacaoRepository avaliacoes = mock(AvaliacaoRepository.class);
    private final ClienteMobileController controller =
            new ClienteMobileController(usuarios, quadras, favoritos, reservas, avaliacoes, mock(PagamentoRepository.class));
    private final Jwt jwt = Jwt.withTokenValue("teste")
            .header("alg", "HS256").subject("1").build();

    @Test
    void bloqueiaAdministradoresNosEndpointsMobile() {
        when(usuarios.findById(1L)).thenReturn(Optional.of(usuario(1L, "Administrador")));

        var erro = assertThrows(ResponseStatusException.class, () -> controller.favoritos(jwt));

        assertEquals(HttpStatus.FORBIDDEN, erro.getStatusCode());
        verifyNoInteractions(favoritos);
    }

    @Test
    void bloqueiaAvaliacaoDeReservaDeOutroCliente() {
        when(usuarios.findById(1L)).thenReturn(Optional.of(usuario(1L, "Cliente")));
        when(reservas.buscarPorIdComBloqueio(10L)).thenReturn(Optional.of(reserva(usuario(2L, "Cliente"), "Confirmada")));

        var erro = assertThrows(ResponseStatusException.class,
                () -> controller.avaliar(jwt, 10L, new ClienteMobileController.Avaliar(5, "")));

        assertEquals(HttpStatus.NOT_FOUND, erro.getStatusCode());
        verifyNoInteractions(avaliacoes);
    }

    @Test
    void bloqueiaAvaliacaoDeReservaPendente() {
        Usuario cliente = usuario(1L, "Cliente");
        when(usuarios.findById(1L)).thenReturn(Optional.of(cliente));
        when(reservas.buscarPorIdComBloqueio(10L)).thenReturn(Optional.of(reserva(cliente, "Pendente")));

        var erro = assertThrows(ResponseStatusException.class,
                () -> controller.avaliar(jwt, 10L, new ClienteMobileController.Avaliar(5, "")));

        assertEquals(HttpStatus.CONFLICT, erro.getStatusCode());
        verifyNoInteractions(avaliacoes);
    }

    @Test
    void atualizaAvaliacaoExistenteAposReservaConfirmada() {
        Usuario cliente = usuario(1L, "Cliente");
        Reserva reserva = reserva(cliente, "Confirmada");
        Avaliacao anterior = new Avaliacao();
        anterior.setId(20L);
        when(usuarios.findById(1L)).thenReturn(Optional.of(cliente));
        when(reservas.buscarPorIdComBloqueio(10L)).thenReturn(Optional.of(reserva));
        when(quadras.buscarPorIdComBloqueio(3L)).thenReturn(Optional.of(reserva.getQuadra()));
        when(avaliacoes.findFirstByUsuarioIdAndQuadraIdOrderByIdDesc(1L, 3L)).thenReturn(Optional.of(anterior));

        controller.avaliar(jwt, 10L, new ClienteMobileController.Avaliar(4, "Boa quadra"));

        var captor = ArgumentCaptor.forClass(Avaliacao.class);
        verify(avaliacoes).save(captor.capture());
        assertEquals(20L, captor.getValue().getId());
        assertEquals(4.0, captor.getValue().getNota());
        assertEquals("Boa quadra", captor.getValue().getComentario());
    }

    private static Usuario usuario(Long id, String perfil) {
        Usuario usuario = new Usuario();
        usuario.setId(id);
        usuario.setPerfil(perfil);
        return usuario;
    }

    private static Reserva reserva(Usuario cliente, String descricaoStatus) {
        Quadra quadra = new Quadra();
        quadra.setId(3L);
        ReservaStatus status = new ReservaStatus();
        status.setDescricao(descricaoStatus);
        Reserva reserva = new Reserva();
        reserva.setUsuario(cliente);
        reserva.setQuadra(quadra);
        reserva.setStatus(status);
        reserva.setData(HorarioLocaSport.hoje().minusDays(1));
        reserva.setHora_Fim(LocalTime.NOON);
        return reserva;
    }
}
