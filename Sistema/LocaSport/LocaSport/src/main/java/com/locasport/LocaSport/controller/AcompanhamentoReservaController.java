package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.Service.Autorizacao;
import com.locasport.LocaSport.config.HorarioLocaSport;
import com.locasport.LocaSport.dto.NotificacaoClienteResponse;
import com.locasport.LocaSport.repository.NotificacaoClienteRepository;
import com.locasport.LocaSport.repository.PagamentoRepository;
import com.locasport.LocaSport.repository.ReservaRepository;
import com.locasport.LocaSport.repository.UsuarioRepository;
import com.locasport.LocaSport.dto.IndicadoresPainel.Dia;
import com.locasport.LocaSport.dto.IndicadoresPainel.Estrutura;
import com.locasport.LocaSport.dto.IndicadoresPainel.Financeiro;
import com.locasport.LocaSport.dto.IndicadoresPainel.Reservas;
import org.springframework.jdbc.core.DataClassRowMapper;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.TreeSet;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ProblemDetail;
import org.springframework.transaction.annotation.Isolation;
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

    // PDF e Excel são montados no navegador. Limite também o total retido no servidor.
    private int limiteExportacao = 1000;

    @Value("${locasport.exportacao.limite:1000}")
    void configurarLimite(int limite) {
        if (limite < 1 || limite > 5000) throw new IllegalArgumentException("Limite de exportação fora de 1 a 5000.");
        limiteExportacao = limite;
    }

    static class ExportacaoExcedida extends RuntimeException {}

    @ExceptionHandler(ExportacaoExcedida.class)
    ProblemDetail limiteExcedido() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY,
                "A exportação permite até " + limiteExportacao + " reservas. Restrinja o período ou os filtros.");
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
    private static final String ESCOPO = """
            WHERE (a.administrador_id=:usuario OR EXISTS (
                SELECT 1 FROM usuario gestor WHERE gestor.id=:usuario AND LOWER(gestor.perfil)='superadmin'
            ))
            """;

    public record Filtros(@DateTimeFormat(iso = DATE) LocalDate inicio, @DateTimeFormat(iso = DATE) LocalDate fim, Long arena, Long quadra, String cliente,
            String statusReserva, String statusPagamento, String formaPagamento, Long administrador) {
        public Filtros(LocalDate inicio, LocalDate fim, Long arena, Long quadra, String cliente,
                String statusReserva, String statusPagamento, String formaPagamento) {
            this(inicio, fim, arena, quadra, cliente, statusReserva, statusPagamento, formaPagamento, null);
        }
    }

    @GetMapping("/reservas/painel/relatorio")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> relatorio(@AuthenticationPrincipal Jwt jwt, @ModelAttribute Filtros filtros,
            @RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "false") boolean crescente,
            @RequestParam(defaultValue = "false") boolean exportar) {
        return consultarRelatorio(jwt, filtros, pagina, crescente, exportar, true);
    }

    @GetMapping("/reservas/painel/relatorio/pagina")
    @Transactional(readOnly = true)
    public Map<String, Object> paginaRelatorio(@AuthenticationPrincipal Jwt jwt, @ModelAttribute Filtros filtros,
            @RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "false") boolean crescente) {
        return consultarRelatorio(jwt, filtros, pagina, crescente, false, false);
    }

    private Map<String, Object> consultarRelatorio(Jwt jwt, Filtros filtros, int pagina, boolean crescente,
            boolean exportar, boolean incluirIndicadores) {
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
        filtro(where, params, "administrador", "a.administrador_id=:administrador", filtros.administrador());
        filtro(where, params, "quadra", "q.id=:quadra", filtros.quadra());
        filtro(where, params, "cliente", "LOCATE(LOWER(:cliente),LOWER(u.nome))>0", filtros.cliente());
        filtro(where, params, "statusReserva", "LOWER(rs.descricao)=LOWER(:statusReserva)", filtros.statusReserva());
        filtro(where, params, "statusPagamento", "LOWER(CASE WHEN p.aprovacao_simulada THEN 'Simulado' ELSE COALESCE(ps.descricao,'Sem cobrança') END)=LOWER(:statusPagamento)", filtros.statusPagamento());
        filtro(where, params, "formaPagamento", "LOWER(p.metodo_pagamento)=LOWER(:formaPagamento)", filtros.formaPagamento());
        String ordem = crescente ? " ASC" : " DESC";
        String ordenar = " ORDER BY r.data" + ordem + ",r.hora_inicio" + ordem + ",r.id" + ordem;
        String sql = linhasRelatorio(where, ordenar);
        if (!incluirIndicadores) {
            return Map.of("registros", banco.queryForList(sql, params.addValue("lote", 25)));
        }
        var indicadores = banco.queryForObject("""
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
                """ + VINCULOS + where, params, DataClassRowMapper.newInstance(Financeiro.class));
        long total = indicadores.total();
        if (exportar && total > limiteExportacao) throw new ExportacaoExcedida();
        var registros = exportar ? exportar(sql, params, total)
                : banco.queryForList(sql, params.addValue("lote", 25));
        return Map.of("registros", registros, "indicadores", indicadores, "limiteExportacao", limiteExportacao);
    }

    // A tabela e os arquivos usam os mesmos campos. Não agregar o histórico financeiro por página.
    private static String linhasRelatorio(StringBuilder where, String ordenar) {
        return LINHA + """
                , r.valor AS valorTotal, COALESCE(p.valor_taxa,r.valor_taxa_registrado) AS valorTaxa,
                  CASE WHEN LOWER(rs.descricao)='cancelada' THEN NULL
                       ELSE COALESCE(p.valor_restante,r.valor-r.valor_taxa_registrado) END AS valorRestante,
                  p.metodo_pagamento AS formaPagamento,
                  CASE WHEN p.aprovacao_simulada THEN 'Simulado' ELSE COALESCE(ps.descricao,'Sem cobrança') END AS statusPagamento
                """ + LISTA + " LEFT JOIN usuario u ON u.id=r.usuario_id " + PAGAMENTO_EXIBIDO
                + where + ordenar + " LIMIT :lote OFFSET :offset";
    }

    private List<Map<String, Object>> exportar(String sql, MapSqlParameterSource params, long total) {
        var registros = new ArrayList<Map<String, Object>>();
        while (registros.size() < total) {
            int lote = (int) Math.min(200, total - registros.size());
            var parte = banco.queryForList(sql, params.addValue("offset", registros.size()).addValue("lote", lote));
            if (parte.size() != lote) throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Não foi possível obter todas as reservas. Atualize o relatório.");
            registros.addAll(parte);
        }
        return registros;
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

    private static final String EXPIRADA = """
            EXISTS (SELECT 1 FROM log_reserva l WHERE l.reserva_id=r.id AND l.acao='ExpiracaoAutomatica')
            """;
    private static final String ABA = "CASE WHEN " + EXPIRADA + """
            THEN 'Histórico'
            WHEN LOWER(TRIM(rs.descricao))='confirmada' AND TIMESTAMP(r.data,r.hora_fim)>:agora THEN 'Próximas'
            WHEN LOWER(TRIM(rs.descricao))='pendente' OR LOWER(TRIM(rs.descricao)) LIKE 'aguardando %' THEN 'Pendentes'
            ELSE 'Histórico' END
            """;
    private static final String PAGAMENTO = "CASE WHEN p.aprovacao_simulada THEN 'Simulado' ELSE COALESCE(ps.descricao,'Sem cobrança') END";

    @GetMapping("/reservas/painel/lista")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> lista(@AuthenticationPrincipal Jwt jwt, @ModelAttribute Filtros filtros,
            @RequestParam(defaultValue = "Próximas") String aba, @RequestParam(defaultValue = "") String busca,
            @RequestParam(defaultValue = "1") int pagina, @RequestParam(defaultValue = "12") int tamanho) {
        if (filtros.inicio() != null && filtros.fim() != null && filtros.fim().isBefore(filtros.inicio())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Período inválido.");
        }
        var totais = new LinkedHashMap<String, Long>();
        for (String nome : List.of("Próximas", "Pendentes", "Histórico")) totais.put(nome, 0L);
        if (!totais.containsKey(aba) || pagina < 1 || tamanho < 1 || tamanho > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Aba ou paginação inválida.");
        }
        var agora = HorarioLocaSport.agoraLocal().withNano(0);
        var params = new MapSqlParameterSource("usuario", usuario(jwt, "Administrador"))
                .addValue("agora", agora).addValue("aba", aba).addValue("tamanho", tamanho);
        var base = new StringBuilder(LISTA).append(" LEFT JOIN usuario u ON u.id=r.usuario_id ")
                .append(PAGAMENTO_EXIBIDO).append(ESCOPO);
        filtro(base, params, "inicio", "r.data >= :inicio", filtros.inicio());
        filtro(base, params, "fim", "r.data <= :fim", filtros.fim());
        filtro(base, params, "arena", "a.id=:arena", filtros.arena());
        filtro(base, params, "quadra", "q.id=:quadra", filtros.quadra());
        var condicao = new StringBuilder("1=1");
        filtro(condicao, params, "cliente", "LOCATE(:cliente,u.nome)>0", filtros.cliente());
        filtro(condicao, params, "statusReserva", "rs.descricao=:statusReserva", filtros.statusReserva());
        filtro(condicao, params, "statusPagamento", PAGAMENTO + "=:statusPagamento", filtros.statusPagamento());
        filtro(condicao, params, "formaPagamento", "p.metodo_pagamento=:formaPagamento", filtros.formaPagamento());
        filtro(condicao, params, "busca", """
                (LOCATE(:busca,u.nome)>0 OR LOCATE(:busca,q.descricao)>0 OR LOCATE(:busca,a.nome)>0
                 OR LOCATE(:busca,CAST(r.id AS CHAR))>0)
                """, busca.strip().replaceFirst("^#", ""));

        // As opções abrangem o período e as arenas, mesmo quando a página ou a aba está vazia.
        var estados = new TreeSet<String>();
        var pagamentos = new TreeSet<String>();
        var meios = new TreeSet<String>();
        String grupos = "SELECT " + ABA + " AS categoria, rs.descricao AS situacao, " + PAGAMENTO
                + " AS pagamentoExibido, p.metodo_pagamento AS meio, COUNT(CASE WHEN " + condicao
                + " THEN 1 END) AS quantidade " + base + " GROUP BY categoria, situacao, pagamentoExibido, meio";
        banco.query(grupos, params, rs -> {
            totais.merge(rs.getString("categoria"), rs.getLong("quantidade"), Long::sum);
            if (rs.getString("situacao") != null) estados.add(rs.getString("situacao"));
            pagamentos.add(rs.getString("pagamentoExibido"));
            if (rs.getString("meio") != null) meios.add(rs.getString("meio"));
        });

        long total = totais.get(aba);
        long atual = Math.min(pagina, Math.max(1, (total + tamanho - 1) / tamanho));
        params.addValue("offset", (atual - 1) * tamanho);
        String ordem = aba.equals("Histórico") ? " DESC" : " ASC";
        String sql = LINHA + ",r.valor AS valorTotal, p.metodo_pagamento AS formaPagamento, "
                + PAGAMENTO + " AS statusPagamento, " + EXPIRADA + " AS expiracaoAutomatica "
                + base + " AND " + condicao + " AND " + ABA + "=:aba ORDER BY r.data" + ordem
                + ",r.hora_inicio" + ordem + ",r.id" + ordem + " LIMIT :tamanho OFFSET :offset";
        return Map.of("registros", total == 0 ? List.of() : banco.queryForList(sql, params),
                "pagina", atual, "tamanho", tamanho, "total", total, "totais", totais,
                "estadosReserva", estados, "estadosPagamento", pagamentos, "meios", meios,
                "agora", agora.format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE_TIME));
    }

    private static final String PROXIMAS = """
            LOWER(rs.descricao)='confirmada' AND (r.data>:hoje OR (r.data=:hoje AND r.hora_fim>:hora))
            """;

    private MapSqlParameterSource parametrosPainel(Jwt jwt) {
        var agora = HorarioLocaSport.agoraLocal();
        return new MapSqlParameterSource("usuario", usuario(jwt, "Administrador"))
                .addValue("hoje", agora.toLocalDate()).addValue("hora", agora.toLocalTime())
                .addValue("inicio", agora.toLocalDate().with(java.time.DayOfWeek.MONDAY));
    }

    private Reservas indicadoresReservas(MapSqlParameterSource params, String where) {
        // No máximo sete dias e um grupo para as reservas fora da semana.
        String sql = """
                SELECT CASE WHEN r.data BETWEEN :inicio AND DATE_ADD(:inicio, INTERVAL 6 DAY)
                       THEN r.data END AS diaSemana,
                       COUNT(CASE WHEN LOWER(rs.descricao)<>'cancelada' THEN 1 END) AS quantidade,
                       COUNT(CASE WHEN LOWER(rs.descricao)='pendente' THEN 1 END) AS pendentes,
                       COUNT(CASE WHEN %s THEN 1 END) AS proximas
                """.formatted(PROXIMAS) + LISTA + where + " GROUP BY diaSemana";
        return banco.query(sql, params, rs -> {
            long pendentes = 0, proximas = 0;
            var totais = new LinkedHashMap<LocalDate, Long>();
            while (rs.next()) {
                pendentes += rs.getLong("pendentes");
                proximas += rs.getLong("proximas");
                var data = rs.getObject("diaSemana", LocalDate.class);
                if (data != null) totais.put(data, rs.getLong("quantidade"));
            }
            LocalDate inicio = (LocalDate) params.getValue("inicio");
            var semana = inicio.datesUntil(inicio.plusDays(7))
                    .map(data -> new Dia(data, totais.getOrDefault(data, 0L))).toList();
            return new Reservas(totais.getOrDefault(params.getValue("hoje"), 0L), pendentes, proximas, semana);
        });
    }

    @GetMapping("/reservas/painel/resumo")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> resumo(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) Long arena) {
        var params = parametrosPainel(jwt);
        var where = new StringBuilder(ESCOPO);
        filtro(where, params, "arena", "a.id=:arena", arena);
        var arenas = banco.queryForList("SELECT a.id,a.nome FROM arena a " + ESCOPO + " ORDER BY a.nome,a.id", params);
        var estrutura = banco.queryForObject("""
                SELECT COUNT(DISTINCT a.id) AS arenas,
                  COUNT(DISTINCT CASE WHEN LOWER(TRIM(s.descricao))='ativa' THEN a.id END) AS arenasAtivas,
                  COUNT(DISTINCT CASE WHEN LOWER(TRIM(s.descricao))='inativa' THEN a.id END) AS arenasInativas,
                  COUNT(CASE WHEN qs.descricao IS NULL OR LOWER(qs.descricao)<>'excluída' THEN q.id END) AS total,
                  COUNT(CASE WHEN LOWER(TRIM(qs.descricao)) IN ('ativa','ativo') THEN q.id END) AS ativas,
                  COUNT(CASE WHEN LOWER(TRIM(qs.descricao)) IN ('inativa','inativo') THEN q.id END) AS inativas,
                  COUNT(CASE WHEN LOWER(TRIM(qs.descricao)) IN ('interditada','interditado') THEN q.id END) AS interditadas
                FROM arena a LEFT JOIN arena_status s ON s.id=a.status_id
                LEFT JOIN quadra q ON q.arena_id=a.id LEFT JOIN quadra_status qs ON qs.id=q.status_id
                """ + where, params, DataClassRowMapper.newInstance(Estrutura.class));
        var indicadores = indicadoresReservas(params, where.toString());
        var agenda = banco.queryForList(LINHA + LISTA + " LEFT JOIN usuario u ON u.id=r.usuario_id " + where
                + " AND " + PROXIMAS + " ORDER BY r.data,r.hora_inicio,r.id LIMIT 5", params);
        return Map.of("indicadores", indicadores, "proximas", agenda, "arenas", arenas, "estrutura", estrutura);
    }

    @GetMapping("/reservas/painel/relatorio/resumo")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> resumoRelatorio(@AuthenticationPrincipal Jwt jwt) {
        var params = parametrosPainel(jwt);
        var tarifas = banco.queryForList("""
                SELECT t.id, t.dia_semana AS diaSemana, TIME_FORMAT(t.hora_inicio,'%H:%i') AS horaInicio,
                       TIME_FORMAT(t.hora_fim,'%H:%i') AS horaFim, t.valor,
                       COALESCE(NULLIF(q.descricao,''),CONCAT('Quadra ',q.id)) AS nomeQuadra,
                       COALESCE(NULLIF(a.nome,''),NULLIF(a.descricao,''),CONCAT('Arena ',a.id)) AS nomeArena
                FROM tarifa t JOIN quadra q ON q.id=t.quadra_id JOIN arena a ON a.id=q.arena_id
                LEFT JOIN quadra_status qs ON qs.id=q.status_id
                """ + ESCOPO + """
                AND t.fl_ativo=TRUE
                  AND (qs.descricao IS NULL OR LOWER(qs.descricao)<>'excluída')
                ORDER BY a.id,q.id,t.id
                """, params);
        return Map.of("indicadores", indicadoresReservas(params, ESCOPO), "tarifas", tarifas);
    }

    @GetMapping("/reservas/painel/relatorio/opcoes")
    public Map<String, Object> opcoes(@AuthenticationPrincipal Jwt jwt) {
        var parametros = Map.of("usuario", usuario(jwt, "Administrador"));
        return Map.of("arenas", banco.queryForList("SELECT a.id,a.nome FROM arena a " + ESCOPO + " ORDER BY a.nome,a.id", parametros), "quadras", banco.queryForList("""
                SELECT q.id,q.descricao,q.arena_id AS arenaId FROM quadra q JOIN arena a ON a.id=q.arena_id
                """ + ESCOPO + """
                ORDER BY q.descricao,q.id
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
                    .filter(u -> "Administrador".equals(perfil) ? Autorizacao.painel(u) : perfil.equalsIgnoreCase(u.getPerfil())).orElseThrow(
                            () -> new ResponseStatusException(HttpStatus.FORBIDDEN)).getId();
        } catch (NumberFormatException erro) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
    }
}

