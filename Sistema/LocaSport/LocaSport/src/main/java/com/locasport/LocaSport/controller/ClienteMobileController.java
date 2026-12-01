package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.config.HorarioLocaSport;
import java.time.Instant;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.HashMap;

import com.locasport.LocaSport.model.*;
import com.locasport.LocaSport.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/cliente")
public class ClienteMobileController {
    private final UsuarioRepository usuarios;
    private final QuadraRepository quadras;
    private final FavoritoRepository favoritos;
    private final ReservaRepository reservas;
    private final AvaliacaoRepository avaliacoes;
    private final PagamentoRepository pagamentos;

    public ClienteMobileController(UsuarioRepository usuarios, QuadraRepository quadras,
            FavoritoRepository favoritos, ReservaRepository reservas, AvaliacaoRepository avaliacoes,
            PagamentoRepository pagamentos) {
        this.usuarios = usuarios;
        this.quadras = quadras;
        this.favoritos = favoritos;
        this.reservas = reservas;
        this.avaliacoes = avaliacoes;
        this.pagamentos = pagamentos;
    }

    @GetMapping("/favoritos")
    public List<Long> favoritos(@AuthenticationPrincipal Jwt jwt) {
        return favoritos.listarIds(cliente(jwt).getId());
    }

    @PutMapping("/favoritos/{quadraId}")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void favoritar(@AuthenticationPrincipal Jwt jwt, @PathVariable Long quadraId) {
        Usuario cliente = cliente(jwt);
        Quadra quadra = quadraBloqueada(quadraId);
        if (quadra.getStatus() == null || !"ativa".equalsIgnoreCase(quadra.getStatus().getDescricao())
                || quadra.getArena() == null || quadra.getArena().getStatus() == null
                || !"ativa".equalsIgnoreCase(quadra.getArena().getStatus().getDescricao())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Quadra indisponível.");
        }
        if (!favoritos.existsByUsuarioIdAndQuadraId(cliente.getId(), quadraId)) {
            favoritos.save(new Favorito(cliente, quadra));
        }
    }

    @DeleteMapping("/favoritos/{quadraId}")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void desfavoritar(@AuthenticationPrincipal Jwt jwt, @PathVariable Long quadraId) {
        Usuario cliente = cliente(jwt);
        quadras.buscarPorIdComBloqueio(quadraId);
        favoritos.deleteByUsuarioIdAndQuadraId(cliente.getId(), quadraId);
    }

    @GetMapping("/reservas")
    @Transactional(readOnly = true)
    public List<MinhaReserva> reservas(@AuthenticationPrincipal Jwt jwt) {
        Long id = cliente(jwt).getId();
        Instant instante = Instant.now();
        LocalDateTime agora = HorarioLocaSport.emHorarioLocal(instante);
        var reservasComPix = pagamentos.listarReservasComPixPendente(id, HorarioLocaSport.emUtc(instante), null);
        var reservasComCartao = pagamentos.listarReservasComCartaoPendente(id, HorarioLocaSport.emUtc(instante), null);
        var formas = new HashMap<Long, String>();
        pagamentos.listarFormasDasReservas(id).forEach(forma -> formas.put(forma.getReservaId(), forma.getFormaPagamento()));
        var expiradas = reservas.minhasReservasExpiradas(id);
        return reservas.minhasReservas(id).stream().map(r -> new MinhaReserva(
                r.getId(), r.getQuadra() == null ? null : r.getQuadra().getId(),
                r.getQuadra() == null ? null : r.getQuadra().getDescricao(),
                r.getQuadra() == null || r.getQuadra().getArena() == null ? null : r.getQuadra().getArena().getNome(),
                r.getData(), r.getHora_Inicio(), r.getHora_Fim(),
                r.getStatus() == null ? null : r.getStatus().getDescricao(), r.isStatus_Pagamento(), podeAvaliar(r, agora), reservasComPix.contains(r.getId()),
                reservasComCartao.contains(r.getId()), r.getData() != null && r.getHora_Inicio() != null
                        && r.getData().atTime(r.getHora_Inicio()).isAfter(agora)
                        && r.getStatus() != null && ("Pendente".equalsIgnoreCase(r.getStatus().getDescricao())
                            || "Confirmada".equalsIgnoreCase(r.getStatus().getDescricao())),
                formas.get(r.getId()), expiradas.contains(r.getId()))).toList();
    }

    @GetMapping("/quadras/{quadraId}/avaliacoes")
    public List<AvaliacaoPublica> avaliacoes(@AuthenticationPrincipal Jwt jwt, @PathVariable Long quadraId) {
        cliente(jwt);
        return avaliacoes.findTop30ByQuadraIdOrderByDataDescIdDesc(quadraId).stream()
                .map(a -> new AvaliacaoPublica(a.getId(), a.getNota(), a.getComentario(), a.getData())).toList();
    }

    @PutMapping("/reservas/{reservaId}/avaliacao")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void avaliar(@AuthenticationPrincipal Jwt jwt, @PathVariable Long reservaId,
            @RequestBody Avaliar dados) {
        Usuario cliente = cliente(jwt);
        if (dados.nota() == null || dados.nota() < 1 || dados.nota() > 5
                || (dados.comentario() != null && dados.comentario().length() > 255)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe uma nota de 1 a 5 e até 255 caracteres.");
        }

        Reserva reserva = reservas.buscarPorIdComBloqueio(reservaId)
                .filter(r -> r.getUsuario() != null && cliente.getId().equals(r.getUsuario().getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reserva não encontrada."));
        LocalDateTime agora = HorarioLocaSport.agoraLocal();
        if (!podeAvaliar(reserva, agora)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A avaliação fica disponível após o fim da reserva confirmada.");
        }
        Quadra quadra = quadraBloqueada(reserva.getQuadra().getId());
        Avaliacao avaliacao = avaliacoes.findFirstByUsuarioIdAndQuadraIdOrderByIdDesc(cliente.getId(), quadra.getId())
                .orElseGet(Avaliacao::new);
        avaliacao.setUsuario(cliente);
        avaliacao.setQuadra(quadra);
        avaliacao.setNota(dados.nota());
        avaliacao.setComentario(dados.comentario());
        avaliacao.setData(agora.toLocalDate());
        avaliacoes.save(avaliacao);
    }

    static boolean podeAvaliar(Reserva r, LocalDateTime agora) {
        return r.getStatus() != null && r.getData() != null && r.getHora_Fim() != null
                && "confirmada".equalsIgnoreCase(r.getStatus().getDescricao())
                && !LocalDateTime.of(r.getData(), r.getHora_Fim()).isAfter(agora);
    }

    private Quadra quadraBloqueada(Long id) {
        return quadras.buscarPorIdComBloqueio(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Quadra não encontrada."));
    }

    private Usuario cliente(Jwt jwt) {
        if (jwt == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        Usuario usuario;
        try {
            usuario = usuarios.findById(Long.valueOf(jwt.getSubject()))
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        } catch (NumberFormatException e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        if (!"cliente".equalsIgnoreCase(usuario.getPerfil())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Acesso exclusivo para clientes.");
        }
        return usuario;
    }

    public record MinhaReserva(Long id, Long quadraId, String quadra, String arena, LocalDate data,
            LocalTime inicio, LocalTime fim, String status, boolean taxaPaga, boolean podeAvaliar, boolean pixDisponivel,
            boolean cartaoPendente, boolean podeCancelar, String formaPagamento, boolean expiracaoAutomatica) {}
    public record AvaliacaoPublica(Long id, double nota, String comentario, LocalDate data) {}
    public record Avaliar(Integer nota, String comentario) {}
}
