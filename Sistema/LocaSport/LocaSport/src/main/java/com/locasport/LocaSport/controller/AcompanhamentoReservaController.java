package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.config.HorarioLocaSport;
import com.locasport.LocaSport.dto.NotificacaoClienteResponse;
import com.locasport.LocaSport.repository.NotificacaoClienteRepository;
import com.locasport.LocaSport.repository.PagamentoRepository;
import com.locasport.LocaSport.repository.ReservaRepository;
import com.locasport.LocaSport.repository.UsuarioRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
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

    private final NotificacaoClienteRepository notificacoes;
    private final ReservaRepository reservas;
    private final PagamentoRepository pagamentos;

    public AcompanhamentoReservaController(NamedParameterJdbcTemplate banco, UsuarioRepository usuarios,
            NotificacaoClienteRepository notificacoes, ReservaRepository reservas, PagamentoRepository pagamentos) {
        this.banco = banco;
        this.usuarios = usuarios;
        this.notificacoes = notificacoes;
        this.reservas = reservas;
        this.pagamentos = pagamentos;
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
              COALESCE(fin.excedente,0) AS valorRecebidoExcedente,
              COALESCE(fin.excedentePendente,0) AS valorEstornoExcedentePendente,
              COALESCE(fin.excedenteEstornado,0) AS valorEstornoExcedenteConfirmado,
              COALESCE(fin.emRevisao,0) AS valorRecebidoEmRevisao,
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
    private static final String PAGAMENTO_EXIBIDO = """
            LEFT JOIN pagamento p ON p.id=(
              SELECT p2.id FROM pagamento p2 WHERE p2.reserva_id=r.id
              ORDER BY EXISTS(SELECT 1 FROM log_pagamento l WHERE l.pagamento_id=p2.id
                  AND l.acao IN ('PagamentoExcedenteMercadoPago', 'PagamentoEmRevisaoDeQuitacao')) ASC,
                (p2.data_confirmacao IS NOT NULL OR p2.data_estorno IS NOT NULL) DESC, p2.id DESC LIMIT 1)
            LEFT JOIN pagamento_status ps ON ps.id=p.status_id
            """;
    private static final String VINCULOS = """
            FROM reserva r LEFT JOIN quadra q ON q.id=r.quadra_id LEFT JOIN arena a ON a.id=q.arena_id
            LEFT JOIN reserva_status rs ON rs.id=r.status_id
            LEFT JOIN usuario u ON u.id=r.usuario_id
            LEFT JOIN reserva_cancelamento c ON c.reserva_id=r.id
            LEFT JOIN log_reserva criacao ON criacao.id=(SELECT MIN(l.id) FROM log_reserva l
              WHERE l.reserva_id=r.id AND l.acao='Criacao')
            LEFT JOIN log_reserva expiracao ON expiracao.id=(SELECT MIN(l.id) FROM log_reserva l
              WHERE l.reserva_id=r.id AND l.acao='ExpiracaoAutomatica')
            LEFT JOIN usuario responsavel ON responsavel.id=c.responsavel_id
            """ + PAGAMENTO_EXIBIDO + """
            LEFT JOIN (
              SELECT pg.reserva_id,
                SUM(CASE WHEN NOT pg.aprovacao_simulada AND (pg.data_confirmacao IS NOT NULL OR pg.data_estorno IS NOT NULL
                         OR LOWER(st.descricao)='aprovado') AND classe.pagamento_id IS NULL
                         THEN pg.valor_taxa ELSE 0 END) AS pago,
                SUM(CASE WHEN classe.excedente THEN pg.valor_taxa ELSE 0 END) AS excedente,
                SUM(CASE WHEN classe.excedente AND pg.data_estorno IS NULL AND op.pagamento_id IS NOT NULL
                         THEN pg.valor_taxa ELSE 0 END) AS excedentePendente,
                SUM(CASE WHEN classe.excedente AND pg.data_estorno IS NOT NULL
                         THEN pg.valor_taxa ELSE 0 END) AS excedenteEstornado,
                SUM(CASE WHEN classe.revisao THEN pg.valor_taxa ELSE 0 END) AS emRevisao,
                SUM(CASE WHEN classe.pagamento_id IS NULL AND pg.data_estorno IS NOT NULL
                         THEN pg.valor_taxa ELSE 0 END) AS estornado,
                MAX(CASE WHEN classe.pagamento_id IS NULL THEN pg.data_estorno END) AS dataEstorno,
                SUM(CASE WHEN classe.pagamento_id IS NULL AND op.pagamento_id IS NOT NULL THEN 1 ELSE 0 END) AS pendentes
              FROM pagamento pg LEFT JOIN pagamento_status st ON st.id=pg.status_id
              LEFT JOIN (
                  SELECT pagamento_id, MAX(acao='PagamentoExcedenteMercadoPago') AS excedente,
                         MAX(acao='PagamentoEmRevisaoDeQuitacao') AS revisao
                  FROM log_pagamento WHERE acao IN ('PagamentoExcedenteMercadoPago','PagamentoEmRevisaoDeQuitacao')
                  GROUP BY pagamento_id
              ) classe ON classe.pagamento_id=pg.id
              LEFT JOIN (
                  SELECT DISTINCT pagamento_id FROM pagamento_operacao WHERE operacao='ESTORNAR' AND concluida=FALSE
              ) op ON op.pagamento_id=pg.id
              GROUP BY pg.reserva_id
            ) fin ON fin.reserva_id=r.id
            """;
    private static final String ADMIN = ", u.nome AS cliente, u.telefone, u.email, COALESCE(responsavel.nome, CASE WHEN expiracao.id IS NOT NULL THEN 'Sistema' END) AS responsavel ";
    private static final String CLIENTE = """
            , a.endereco AS enderecoArena, CASE WHEN expiracao.id IS NOT NULL THEN 1 ELSE 0 END AS expiracaoAutomatica,
              CASE WHEN p.mercado_pago_checkout_pro AND NOT p.aprovacao_simulada
                         AND p.data_confirmacao IS NOT NULL THEN 1 END AS parcelas,
              (SELECT SUM(pg.valor_taxa) FROM pagamento pg WHERE pg.reserva_id=r.id
                 AND pg.data_estorno IS NULL AND EXISTS (
                   SELECT 1 FROM pagamento_operacao op WHERE op.pagamento_id=pg.id
                     AND op.operacao='ESTORNAR' AND op.concluida=FALSE
                 )) AS valorEstornoPendente
            """;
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
                   COALESCE(SUM(fin.excedente),0) AS recebimentosExcedentes,
                   COALESCE(SUM(fin.excedentePendente),0) AS estornosExcedentesPendentes,
                   COALESCE(SUM(fin.excedenteEstornado),0) AS estornosExcedentesConfirmados,
                   COALESCE(SUM(fin.emRevisao),0) AS recebimentosEmRevisao,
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

    private static final String LISTA = """
            FROM reserva r JOIN quadra q ON q.id=r.quadra_id JOIN arena a ON a.id=q.arena_id
            LEFT JOIN reserva_status rs ON rs.id=r.status_id
            """;
    private static final String LINHA = """
            SELECT r.id, DATE_FORMAT(r.data,'%Y-%m-%d') AS data,
                   TIME_FORMAT(r.hora_inicio,'%H:%i') AS inicio, TIME_FORMAT(r.hora_fim,'%H:%i') AS fim,
                   q.descricao AS quadra,a.nome AS arena,u.nome AS cliente,rs.descricao AS statusReserva
            """;

    @GetMapping("/reservas/painel/lista")
    @Transactional(readOnly = true)
    public List<Map<String, Object>> lista(@AuthenticationPrincipal Jwt jwt, @ModelAttribute Filtros filtros) {
        if (filtros.inicio() != null && filtros.fim() != null && filtros.fim().isBefore(filtros.inicio())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A data final deve ser igual ou posterior à inicial.");
        }
        var params = new MapSqlParameterSource("usuario", usuario(jwt, "Administrador"));
        var where = new StringBuilder(ESCOPO);
        filtro(where, params, "inicio", "r.data >= :inicio", filtros.inicio());
        filtro(where, params, "fim", "r.data <= :fim", filtros.fim());
        filtro(where, params, "arena", "a.id=:arena", filtros.arena());
        filtro(where, params, "quadra", "q.id=:quadra", filtros.quadra());
        return banco.queryForList(LINHA + """
                , r.valor AS valorTotal, p.metodo_pagamento AS formaPagamento,
                  CASE WHEN p.aprovacao_simulada THEN 'Simulado' ELSE COALESCE(ps.descricao,'Sem cobrança') END AS statusPagamento,
                  EXISTS (SELECT 1 FROM log_reserva l WHERE l.reserva_id=r.id AND l.acao='ExpiracaoAutomatica') AS expiracaoAutomatica
                """ + LISTA + """
                LEFT JOIN usuario u ON u.id=r.usuario_id
                """ + PAGAMENTO_EXIBIDO + where + " ORDER BY r.data DESC,r.hora_inicio DESC,r.id DESC", params);
    }

    @GetMapping("/reservas/painel/resumo")
    @Transactional(readOnly = true)
    public Map<String, Object> resumo(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) Long arena) {
        var agora = HorarioLocaSport.agoraLocal();
        var params = new MapSqlParameterSource("usuario", usuario(jwt, "Administrador"))
                .addValue("hoje", agora.toLocalDate()).addValue("hora", agora.toLocalTime())
                .addValue("inicio", agora.toLocalDate().minusDays(agora.getDayOfWeek().getValue() - 1));
        var where = new StringBuilder(ESCOPO);
        filtro(where, params, "arena", "a.id=:arena", arena);
        String proximas = " AND LOWER(rs.descricao)='confirmada' AND (r.data>:hoje OR (r.data=:hoje AND r.hora_fim>:hora)) ";
        var indicadores = banco.queryForMap("""
                SELECT COUNT(CASE WHEN LOWER(rs.descricao)='pendente' THEN 1 END) AS pendentes,
                       COUNT(CASE WHEN LOWER(rs.descricao)='confirmada'
                         AND (r.data>:hoje OR (r.data=:hoje AND r.hora_fim>:hora)) THEN 1 END) AS proximas
                """ + LISTA + where, params);
        var semana = banco.queryForList("SELECT DATE_FORMAT(r.data,'%Y-%m-%d') AS data, COUNT(*) AS total "
                + LISTA + where + """
                 AND LOWER(rs.descricao)<>'cancelada' AND r.data BETWEEN :inicio AND DATE_ADD(:inicio, INTERVAL 6 DAY)
                GROUP BY r.data
                """, params);
        var agenda = banco.queryForList(LINHA + LISTA + " LEFT JOIN usuario u ON u.id=r.usuario_id " + where
                + proximas + " ORDER BY r.data,r.hora_inicio,r.id LIMIT 5", params);
        return Map.of("indicadores", indicadores, "semana", semana, "proximas", agenda);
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
    @Transactional(readOnly = true)
    public Map<String, Object> detalhesCliente(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        Long cliente = usuario(jwt, "Cliente");
        var resposta = new LinkedHashMap<>(detalhes(id, cliente, false));
        Instant agora = Instant.now();
        var agoraUtc = HorarioLocaSport.emUtc(agora);
        resposta.put("pixDisponivel", pagamentos.listarReservasComPixPendente(cliente, agoraUtc, id).contains(id));
        resposta.put("cartaoPendente", pagamentos.listarReservasComCartaoPendente(cliente, agoraUtc, id).contains(id));
        resposta.put("podeAvaliar", reservas.findById(id)
                .map(r -> r.getQuadra() != null && ClienteMobileController.podeAvaliar(r, HorarioLocaSport.emHorarioLocal(agora)))
                .orElse(false));
        return resposta;
    }

    private Map<String, Object> detalhes(Long id, Long usuario, boolean admin) {
        return banco.queryForList(RESERVAS + (admin ? ADMIN : CLIENTE) + VINCULOS
                + (admin ? ESCOPO : " WHERE r.usuario_id=:usuario ") + " AND r.id=:id",
                Map.of("id", id, "usuario", usuario)).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reserva não encontrada."));
    }

    private static final String NOTIFICACOES_ADMIN = """
            FROM notificacao_cliente n JOIN reserva r ON r.id=n.reserva_id
            JOIN quadra q ON q.id=r.quadra_id JOIN arena a ON a.id=q.arena_id
            WHERE n.usuario_id=:usuario AND a.administrador_id=:usuario AND LEFT(n.tipo,6)='ADMIN_'
            """;

    @GetMapping("/api/admin/notificacoes")
    @Transactional(readOnly = true)
    public Map<String, Object> notificacoesAdmin(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) Long antes) {
        var params = new MapSqlParameterSource("usuario", usuario(jwt, "Administrador")).addValue("antes", antes);
        var itens = banco.queryForList("""
                SELECT n.id,n.reserva_id AS reservaId,n.titulo,n.mensagem,n.lida,
                       DATE_FORMAT(n.data_criacao,'%Y-%m-%dT%H:%i:%sZ') AS dataCriacao
                """ + NOTIFICACOES_ADMIN + " AND (:antes IS NULL OR n.id<:antes) ORDER BY n.id DESC LIMIT 21", params);
        Long naoLidas = banco.queryForObject("SELECT COUNT(*) " + NOTIFICACOES_ADMIN + " AND n.lida=FALSE",
                params, Long.class);
        return Map.of("itens", itens.stream().limit(20).toList(), "mais", itens.size() > 20, "naoLidas", naoLidas);
    }

    @PutMapping({"/api/admin/notificacoes/{id}/lida", "/api/admin/notificacoes/lidas"})
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void marcarLidasAdmin(@AuthenticationPrincipal Jwt jwt, @PathVariable(required = false) Long id) {
        var params = new MapSqlParameterSource("usuario", usuario(jwt, "Administrador")).addValue("id", id);
        banco.update("""
                UPDATE notificacao_cliente n JOIN reserva r ON r.id=n.reserva_id
                JOIN quadra q ON q.id=r.quadra_id JOIN arena a ON a.id=q.arena_id
                SET n.lida=TRUE
                WHERE n.usuario_id=:usuario AND a.administrador_id=:usuario AND LEFT(n.tipo,6)='ADMIN_'
                  AND n.lida=FALSE AND (:id IS NULL OR n.id=:id)
                """, params);
    }

    @GetMapping("/api/cliente/notificacoes")
    @Transactional(readOnly = true)
    public List<NotificacaoClienteResponse> notificacoes(@AuthenticationPrincipal Jwt jwt) {
        return notificacoes.listar(usuario(jwt, "Cliente"));
    }

    @PutMapping("/api/cliente/notificacoes/{id}/lida")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void marcarLida(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        notificacoes.marcarLidas(usuario(jwt, "Cliente"), id);
    }

    @PutMapping("/api/cliente/notificacoes/lidas")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void marcarTodas(@AuthenticationPrincipal Jwt jwt) {
        notificacoes.marcarLidas(usuario(jwt, "Cliente"), null);
    }

    private Long usuario(Jwt jwt, String perfil) {
        if (jwt == null || jwt.getSubject() == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        try {
            return usuarios.findById(Long.valueOf(jwt.getSubject()))
                    .filter(u -> perfil.equalsIgnoreCase(u.getPerfil())).orElseThrow(
                            () -> new ResponseStatusException(HttpStatus.FORBIDDEN)).getId();
        } catch (NumberFormatException erro) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
    }
}

