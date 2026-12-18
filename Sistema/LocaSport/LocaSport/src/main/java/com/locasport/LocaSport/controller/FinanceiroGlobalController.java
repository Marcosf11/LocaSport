package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.Service.Autorizacao;
import com.locasport.LocaSport.repository.UsuarioRepository;
import java.time.LocalDate;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/superadmin")
@Transactional(readOnly = true)
public class FinanceiroGlobalController {
    private final NamedParameterJdbcTemplate banco;
    private final UsuarioRepository usuarios;

    public FinanceiroGlobalController(NamedParameterJdbcTemplate banco, UsuarioRepository usuarios) {
        this.banco = banco;
        this.usuarios = usuarios;
    }

    private void autorizar(Jwt jwt) {
        Autorizacao.exigirGlobal(usuarios.findById(Long.valueOf(jwt.getSubject()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED)));
    }

    private static final String BASE = """
            FROM pagamento p LEFT JOIN pagamento_status ps ON ps.id=p.status_id
            LEFT JOIN reserva r ON r.id=p.reserva_id LEFT JOIN quadra q ON q.id=r.quadra_id
            LEFT JOIN arena a ON a.id=q.arena_id
            LEFT JOIN (
                SELECT pagamento_id, MAX(acao='PagamentoExcedenteMercadoPago') excedente
                FROM log_pagamento WHERE acao IN ('PagamentoExcedenteMercadoPago','PagamentoEmRevisaoDeQuitacao')
                GROUP BY pagamento_id
            ) classe ON classe.pagamento_id=p.id
            """;

    private static final String ESTADO = """
            CASE WHEN p.aprovacao_simulada THEN 'Simulado'
                 WHEN p.data_estorno IS NOT NULL THEN 'Estornado'
                 WHEN classe.excedente THEN 'Excedente'
                 WHEN classe.pagamento_id IS NOT NULL THEN 'Em revisão'
                 ELSE COALESCE(ps.descricao,'Indefinido') END
            """;

    private static final String CAMPOS = """
            SELECT p.id,p.reserva_id AS reservaId,a.nome AS arena,q.descricao AS quadra,
                p.metodo_pagamento AS metodo,p.valor_total AS locacao,p.valor_taxa AS taxa,
                p.data_criacao AS criado,p.data_confirmacao AS confirmado,p.data_estorno AS estornado,
                EXISTS(SELECT 1 FROM pagamento_operacao op WHERE op.pagamento_id=p.id
                    AND op.operacao='ESTORNAR' AND op.concluida=FALSE) AS estornoPendente,
            """ + ESTADO + " AS situacao ";

    private static final String TOTAIS = """
            SELECT COUNT(*) AS total,
                COALESCE(SUM(CASE WHEN NOT p.aprovacao_simulada AND classe.pagamento_id IS NULL
                AND (p.data_confirmacao IS NOT NULL OR p.data_estorno IS NOT NULL OR LOWER(ps.descricao)='aprovado')
                THEN p.valor_taxa ELSE 0 END),0) AS recebidas,
                COALESCE(SUM(CASE WHEN NOT p.aprovacao_simulada AND classe.pagamento_id IS NULL
                AND p.data_estorno IS NOT NULL THEN p.valor_taxa ELSE 0 END),0) AS estornadas
            """;

    @GetMapping("/dashboard")
    public Map<String, Object> dashboard(@AuthenticationPrincipal Jwt jwt) {
        autorizar(jwt);
        var contas = banco.queryForMap("""
                SELECT COUNT(*) AS total, COUNT(CASE WHEN LOWER(s.descricao)='ativo' THEN 1 END) AS ativos
                FROM usuario u LEFT JOIN usuario_status s ON s.id=u.status_id
                WHERE LOWER(u.perfil)='administrador'
                """, Map.of());
        var reservas = banco.queryForMap("""
                SELECT COUNT(*) AS total,
                    COUNT(CASE WHEN LOWER(s.descricao)='confirmada' THEN 1 END) AS confirmadas,
                    COUNT(CASE WHEN LOWER(s.descricao)='cancelada' THEN 1 END) AS canceladas
                FROM reserva r LEFT JOIN reserva_status s ON s.id=r.status_id
                """, Map.of());
        return Map.of("administradores", contas, "reservas", reservas,
                "financeiro", banco.queryForMap(TOTAIS + BASE, Map.of()));
    }

    @GetMapping("/pagamentos")
    public Map<String, Object> pagamentos(@AuthenticationPrincipal Jwt jwt, @RequestParam(required=false) Long arena,
            @RequestParam(required=false) LocalDate inicio, @RequestParam(required=false) LocalDate fim,
            @RequestParam(required=false) String status, @RequestParam(defaultValue="0") int pagina) {
        autorizar(jwt);
        if (pagina < 0 || inicio != null && fim != null && inicio.isAfter(fim)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        var params = new MapSqlParameterSource("offset", 25L * pagina);
        var sql = new StringBuilder(BASE).append(" WHERE 1=1");
        if (arena != null) {
            sql.append(" AND a.id=:arena");
            params.addValue("arena", arena);
        }
        if (inicio != null) {
            sql.append(" AND p.data_criacao >= :inicio");
            params.addValue("inicio", inicio.atStartOfDay());
        }
        if (fim != null) {
            sql.append(" AND p.data_criacao < :fim");
            params.addValue("fim", fim.plusDays(1).atStartOfDay());
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND ").append(ESTADO).append("=:status");
            params.addValue("status", status);
        }
        return Map.of("resumo", banco.queryForMap(TOTAIS + sql, params), "itens",
                banco.queryForList(CAMPOS + sql + " ORDER BY p.id DESC LIMIT 25 OFFSET :offset", params));
    }

    @GetMapping("/pagamentos/{id}")
    public Map<String, Object> detalhe(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        autorizar(jwt);
        return banco.queryForList(CAMPOS + BASE + " WHERE p.id=:id", Map.of("id", id))
                .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
