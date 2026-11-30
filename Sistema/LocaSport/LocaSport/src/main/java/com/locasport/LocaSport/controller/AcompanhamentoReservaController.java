package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.repository.UsuarioRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.format.annotation.DateTimeFormat;
import static org.springframework.format.annotation.DateTimeFormat.ISO.DATE;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class AcompanhamentoReservaController {
    private final NamedParameterJdbcTemplate banco;
    private final UsuarioRepository usuarios;

    public AcompanhamentoReservaController(NamedParameterJdbcTemplate banco, UsuarioRepository usuarios) {
        this.banco = banco;
        this.usuarios = usuarios;
    }

    private static final String RESERVAS = """
            SELECT r.id, DATE_FORMAT(r.data,'%Y-%m-%d') AS data,
              TIME_FORMAT(r.hora_inicio,'%H:%i') AS inicio, TIME_FORMAT(r.hora_fim,'%H:%i') AS fim,
              TIMESTAMPDIFF(MINUTE, TIMESTAMP(r.data,r.hora_inicio), TIMESTAMP(r.data,r.hora_fim)) AS duracao,
              DATE_FORMAT(COALESCE(r.criada_em,criacao.data_hora),'%Y-%m-%dT%H:%i:%sZ') AS criadaEm, DATE_FORMAT(COALESCE(r.data_criacao, DATE(criacao.data_hora)),'%Y-%m-%d') AS dataCriacao, q.descricao AS quadra, a.nome AS arena,
              q.modalidade, rs.descricao AS statusReserva, r.valor AS valorTotal,
              COALESCE(p.percentual_taxa,r.percentual_taxa_registrado) AS percentualTaxa,
              COALESCE(p.valor_taxa,r.valor_taxa_registrado) AS valorTaxa,
              CASE WHEN LOWER(rs.descricao)='cancelada' THEN NULL
                   ELSE COALESCE(p.valor_restante,r.valor-r.valor_taxa_registrado) END AS valorRestante,
              p.metodo_pagamento AS formaPagamento, CASE WHEN p.aprovacao_simulada THEN 'Simulado' ELSE COALESCE(ps.descricao,'Sem cobrança') END AS statusPagamento,
              DATE_FORMAT(CASE WHEN NOT p.aprovacao_simulada THEN p.data_confirmacao END,'%Y-%m-%dT%H:%i:%sZ') AS confirmacaoPagamento, COALESCE(fin.pago,0) AS valorPago,
              COALESCE(fin.estornado,0) AS valorEstornado, DATE_FORMAT(fin.dataEstorno,'%Y-%m-%dT%H:%i:%sZ') AS dataEstorno,
              CASE WHEN fin.pendentes > 0 THEN 'Solicitado'
                   WHEN fin.estornado > 0 THEN 'Confirmado'
                   WHEN c.reserva_id IS NOT NULL OR expiracao.id IS NOT NULL THEN 'Sem estorno' END AS statusEstorno,
              COALESCE(c.motivo, CASE WHEN expiracao.id IS NOT NULL THEN 'Prazo de pagamento expirado.' END) AS motivo,
              DATE_FORMAT(COALESCE(c.data_hora,expiracao.data_hora),'%Y-%m-%dT%H:%i:%sZ') AS canceladaEm,
              COALESCE(c.origem, CASE WHEN expiracao.id IS NOT NULL THEN 'SISTEMA' END) AS origem,
              COALESCE(c.direito_estorno, CASE WHEN expiracao.id IS NOT NULL THEN TRUE END) AS direitoEstorno,
              c.valor_retido AS valorRetido
            """;
    private static final String VINCULOS = """
            FROM reserva r JOIN quadra q ON q.id=r.quadra_id JOIN arena a ON a.id=q.arena_id
            LEFT JOIN reserva_status rs ON rs.id=r.status_id
            LEFT JOIN usuario u ON u.id=r.usuario_id
            LEFT JOIN reserva_cancelamento c ON c.reserva_id=r.id
            LEFT JOIN log_reserva criacao ON criacao.id=(SELECT MIN(l.id) FROM log_reserva l
              WHERE l.reserva_id=r.id AND l.acao='Criacao')
            LEFT JOIN log_reserva expiracao ON expiracao.id=(SELECT MIN(l.id) FROM log_reserva l
              WHERE l.reserva_id=r.id AND l.acao='ExpiracaoAutomatica')
            LEFT JOIN usuario responsavel ON responsavel.id=c.responsavel_id
            LEFT JOIN pagamento p ON p.id=(
              SELECT p2.id FROM pagamento p2 WHERE p2.reserva_id=r.id
              ORDER BY (p2.data_confirmacao IS NOT NULL OR p2.data_estorno IS NOT NULL) DESC, p2.id DESC LIMIT 1)
            LEFT JOIN pagamento_status ps ON ps.id=p.status_id
            LEFT JOIN (
              SELECT pg.reserva_id,
                SUM(CASE WHEN NOT pg.aprovacao_simulada AND (pg.data_confirmacao IS NOT NULL OR pg.data_estorno IS NOT NULL
                         OR LOWER(st.descricao)='aprovado') THEN pg.valor_taxa ELSE 0 END) AS pago,
                SUM(CASE WHEN pg.data_estorno IS NOT NULL THEN pg.valor_taxa ELSE 0 END) AS estornado,
                MAX(pg.data_estorno) AS dataEstorno,
                SUM(CASE WHEN op.id IS NOT NULL AND op.concluida=FALSE THEN 1 ELSE 0 END) AS pendentes
              FROM pagamento pg LEFT JOIN pagamento_status st ON st.id=pg.status_id
              LEFT JOIN pagamento_operacao op ON op.pagamento_id=pg.id AND op.operacao='ESTORNAR'
              GROUP BY pg.reserva_id
            ) fin ON fin.reserva_id=r.id
            """;
    private static final String ADMIN = ", u.nome AS cliente, u.telefone, u.email, COALESCE(responsavel.nome, CASE WHEN expiracao.id IS NOT NULL THEN 'Sistema' END) AS responsavel ";
    private static final String ESCOPO = " WHERE a.administrador_id=:usuario ";

    public record Filtros(@DateTimeFormat(iso = DATE) LocalDate inicio, @DateTimeFormat(iso = DATE) LocalDate fim, Long arena, Long quadra, String cliente,
            String statusReserva, String statusPagamento, String formaPagamento) {}

    @GetMapping("/reservas/painel/relatorio")
    @Transactional(readOnly = true)
    public Map<String, Object> relatorio(@AuthenticationPrincipal Jwt jwt, @ModelAttribute Filtros filtros,
            @RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "false") boolean crescente,
            @RequestParam(defaultValue = "false") boolean exportar) {
        Long usuario = usuario(jwt, "Administrador");
        if (filtros.inicio() != null && filtros.fim() != null && filtros.fim().isBefore(filtros.inicio())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A data final deve ser igual ou posterior à inicial.");
        }
        if (pagina < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Página inválida.");
        var params = new MapSqlParameterSource("usuario", usuario).addValue("offset", pagina * 25L);
        var where = new StringBuilder(ESCOPO);
        filtro(where, params, "inicio", "r.data >= :inicio", filtros.inicio());
        filtro(where, params, "fim", "r.data <= :fim", filtros.fim());
        filtro(where, params, "arena", "a.id=:arena", filtros.arena());
        filtro(where, params, "quadra", "q.id=:quadra", filtros.quadra());
        filtro(where, params, "cliente", "LOCATE(LOWER(:cliente),LOWER(u.nome))>0", filtros.cliente());
        filtro(where, params, "statusReserva", "LOWER(rs.descricao)=LOWER(:statusReserva)", filtros.statusReserva());
        filtro(where, params, "statusPagamento", "LOWER(CASE WHEN p.aprovacao_simulada THEN 'Simulado' ELSE COALESCE(ps.descricao,'Sem cobrança') END)=LOWER(:statusPagamento)", filtros.statusPagamento());
        filtro(where, params, "formaPagamento", "LOWER(p.metodo_pagamento)=LOWER(:formaPagamento)", filtros.formaPagamento());
        var indicadores = banco.queryForMap("""
                SELECT COUNT(*) AS total,
                   COUNT(CASE WHEN LOWER(rs.descricao)='confirmada' THEN 1 END) AS confirmadas,
                   COUNT(CASE WHEN LOWER(rs.descricao)='pendente' THEN 1 END) AS pendentes,
                   COUNT(CASE WHEN LOWER(rs.descricao)='cancelada' THEN 1 END) AS canceladas,
                   COALESCE(SUM(CASE WHEN LOWER(rs.descricao) IN ('pendente','confirmada','ativo') THEN r.valor ELSE 0 END),0) AS locacoesPrevistas,
                   COALESCE(SUM(fin.pago),0) AS taxasRecebidas,
                   COALESCE(SUM(fin.estornado),0) AS taxasEstornadas,
                   COALESCE(SUM(c.valor_retido),0) AS taxasRetidas
                """ + VINCULOS + where, params);
        String ordem = crescente ? " ASC" : " DESC";
        var registros = banco.queryForList(RESERVAS + ADMIN + VINCULOS + where +
                " ORDER BY r.data" + ordem + ",r.hora_inicio" + ordem + ",r.id" + ordem
                + (exportar ? "" : " LIMIT 25 OFFSET :offset"), params);
        return Map.of("registros", registros, "indicadores", indicadores);
    }

    private static void filtro(StringBuilder where, MapSqlParameterSource params, String chave, String sql, Object valor) {
        if (valor == null || valor instanceof String texto && texto.isBlank()) return;
        where.append(" AND ").append(sql);
        params.addValue(chave, valor);
    }

    @GetMapping("/reservas/painel/relatorio/opcoes")
    public Map<String, Object> opcoes(@AuthenticationPrincipal Jwt jwt) {
        var parametros = Map.of("usuario", usuario(jwt, "Administrador"));
        return Map.of("arenas", banco.queryForList("""
                SELECT id,nome FROM arena WHERE administrador_id=:usuario ORDER BY nome,id
                """, parametros), "quadras", banco.queryForList("""
                SELECT q.id,q.descricao,q.arena_id AS arenaId FROM quadra q JOIN arena a ON a.id=q.arena_id
                WHERE a.administrador_id=:usuario ORDER BY q.descricao,q.id
                """, parametros));
    }

    @GetMapping("/reservas/painel/{id}/detalhes")
    public Map<String, Object> detalhesAdmin(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return detalhes(id, usuario(jwt, "Administrador"), true);
    }

    @GetMapping("/api/cliente/reservas/{id}/detalhes")
    public Map<String, Object> detalhesCliente(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return detalhes(id, usuario(jwt, "Cliente"), false);
    }

    private Map<String, Object> detalhes(Long id, Long usuario, boolean admin) {
        return banco.queryForList(RESERVAS + (admin ? ADMIN : "") + VINCULOS
                + (admin ? ESCOPO : " WHERE r.usuario_id=:usuario ") + " AND r.id=:id",
                Map.of("id", id, "usuario", usuario)).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reserva não encontrada."));
    }

    @GetMapping("/api/cliente/notificacoes")
    public List<Map<String, Object>> notificacoes(@AuthenticationPrincipal Jwt jwt) {
        return banco.queryForList("""
                SELECT id, reserva_id AS reservaId, tipo, titulo, mensagem, DATE_FORMAT(data_criacao,'%Y-%m-%dT%H:%i:%sZ') AS dataCriacao, lida
                FROM notificacao_cliente WHERE usuario_id=:usuario ORDER BY data_criacao DESC,id DESC
                """, Map.of("usuario", usuario(jwt, "Cliente")));
    }

    @PutMapping("/api/cliente/notificacoes/{id}/lida")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void marcarLida(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        banco.update("UPDATE notificacao_cliente SET lida=TRUE WHERE usuario_id=:usuario AND id=:id",
                Map.of("usuario", usuario(jwt, "Cliente"), "id", id));
    }

    @PutMapping("/api/cliente/notificacoes/lidas")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void marcarTodas(@AuthenticationPrincipal Jwt jwt) {
        banco.update("UPDATE notificacao_cliente SET lida=TRUE WHERE usuario_id=:usuario AND lida=FALSE",
                Map.of("usuario", usuario(jwt, "Cliente")));
    }

    private Long usuario(Jwt jwt, String perfil) {
        if (jwt == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        try {
            return usuarios.findById(Long.valueOf(jwt.getSubject()))
                    .filter(u -> perfil.equalsIgnoreCase(u.getPerfil())).orElseThrow(
                            () -> new ResponseStatusException(HttpStatus.FORBIDDEN)).getId();
        } catch (NumberFormatException erro) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
    }
}

