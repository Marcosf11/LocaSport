package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.controller.AcompanhamentoReservaController.Filtros;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.*;
import com.locasport.LocaSport.Service.ArenaService;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.orm.jpa.*;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.transaction.support.TransactionTemplate;
import com.locasport.LocaSport.dto.IndicadoresPainel.Financeiro;
import com.locasport.LocaSport.dto.IndicadoresPainel.Estrutura;
import com.locasport.LocaSport.dto.IndicadoresPainel.Reservas;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import static org.mockito.AdditionalAnswers.delegatesTo;
import java.util.*;
import java.util.stream.LongStream;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named = "LOCASPORT_MYSQL_P241_ISOLADO", matches = "true")
class PaginacaoReservasMySqlTest {
    private static final DriverManagerDataSource FONTE = new DriverManagerDataSource(
            "jdbc:mysql://127.0.0.1:33388/locasport_p241_teste?sslMode=DISABLED", "root", "");
    private static final Filtros TODOS = new Filtros(null,null,null,null,null,null,null,null);
    private static final Jwt ADMIN = jwt(1);
    private AcompanhamentoReservaController api;

    private static Jwt jwt(long id) {
        return Jwt.withTokenValue("teste").header("alg","none").subject(Long.toString(id)).build();
    }

    @BeforeAll
    static void dados() {
        String senhaIsolada = System.getenv("LOCASPORT_MYSQL_P241_SENHA");
        if (senhaIsolada != null) FONTE.setPassword(senhaIsolada);
        Flyway.configure().dataSource(FONTE).load().migrate();
        var banco = new JdbcTemplate(FONTE);
        banco.update("""
                INSERT INTO usuario(id,email,perfil,nome,tentativas_login) VALUES
                (1,'a@a.invalid','Administrador','A',0),(2,'b@a.invalid','Administrador','B',0),
                (3,'c@a.invalid','Cliente','João',0),(4,'s@a.invalid','SuperAdmin','Plataforma',0)
                """);
        banco.update("INSERT INTO arena(id,nome,administrador_id,percentual_taxa_reserva) VALUES (11,'Centro',1,10),(12,'Sul',2,10)");
        banco.update("INSERT INTO quadra(id,descricao,arena_id) VALUES (21,'Futebol',11),(22,'Outra',12)");
        banco.update("""
                INSERT INTO reserva(id,quadra_id,usuario_id,data,hora_inicio,hora_fim,valor,status_pagamento,status_id)
                WITH RECURSIVE numeros(n) AS (SELECT 1 UNION ALL SELECT n+1 FROM numeros WHERE n<206)
                SELECT n,IF(n=206,22,21),3,IF(n=205,'2001-01-01','2099-01-01'),'10:00','11:00',50,0,
                  (SELECT id FROM reserva_status WHERE descricao=IF(n=204,'Pendente','Confirmada')) FROM numeros
                """);
        banco.update("""
                INSERT INTO pagamento(reserva_id,status_id,metodo_pagamento,percentual_taxa,valor_restante,valor_taxa,valor_total,aprovacao_simulada)
                SELECT 1,id,'PIX',10,45,5,50,0 FROM pagamento_status WHERE descricao='Aprovado'
                """);
        banco.update("UPDATE arena SET status_id=(SELECT id FROM arena_status WHERE descricao='Ativa') WHERE id=11");
        banco.update("UPDATE quadra SET status_id=(SELECT id FROM quadra_status WHERE descricao='Ativa') WHERE id=21");
        banco.update("INSERT INTO arena(id,nome,administrador_id,percentual_taxa_reserva,status_id) SELECT 13,'Norte',1,10,id FROM arena_status WHERE descricao='Inativa'");
        banco.update("""
                INSERT INTO quadra(id,descricao,arena_id,status_id)
                SELECT 30+id,descricao,13,id FROM quadra_status
                """);
        banco.update("""
                INSERT INTO tarifa(quadra_id,valor,fl_ativo,dia_semana,hora_inicio,hora_fim)
                SELECT id,40,TRUE,'SEGUNDA_FEIRA','09:00','10:00' FROM quadra
                """);
        banco.update("INSERT INTO tarifa(quadra_id,valor,fl_ativo) VALUES(21,50,FALSE)");
        banco.update("""
                INSERT INTO pagamento(reserva_id,status_id,metodo_pagamento,percentual_taxa,valor_restante,valor_taxa,valor_total,aprovacao_simulada)
                SELECT 1,id,'PIX',10,45,5,50,0 FROM pagamento_status WHERE descricao='Pendente'
                """);
        banco.update("UPDATE pagamento SET data_confirmacao=NOW() WHERE status_id=(SELECT id FROM pagamento_status WHERE descricao='Aprovado')");
        banco.update("""
                INSERT INTO reserva(quadra_id,usuario_id,data,hora_inicio,hora_fim,valor,status_pagamento,status_id)
                SELECT 22,3,?,'10:00','11:00',50,0,id FROM reserva_status WHERE descricao IN ('Cancelada','Pendente')
                """, com.locasport.LocaSport.config.HorarioLocaSport.agoraLocal().toLocalDate());
    }

    private Connection conexao;
    private SingleConnectionDataSource fonteTeste;

    @AfterEach
    void fechar() {
        if (fonteTeste != null) fonteTeste.destroy();
    }

    @BeforeEach
    void preparar() throws SQLException {
        var usuarios = mock(UsuarioRepository.class);
        for (long id : List.of(1L,2L)) {
            var u = new Usuario();
            u.setId(id);
            u.setPerfil("Administrador");
            when(usuarios.findById(id)).thenReturn(Optional.of(u));
        }
        conexao = mock(Connection.class, delegatesTo(FONTE.getConnection()));
        fonteTeste = new SingleConnectionDataSource(conexao, true);
        var jdbc = new NamedParameterJdbcTemplate(fonteTeste);
        api = new AcompanhamentoReservaController(jdbc,usuarios,null,null,null);
    }

    @Test void transferenciaAtualizaEscopoJpaSemAlterarReservas() {
        var fabrica = new LocalContainerEntityManagerFactoryBean();
        fabrica.setDataSource(FONTE);
        fabrica.setPackagesToScan("com.locasport.LocaSport.model");
        fabrica.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        fabrica.setJpaPropertyMap(Map.of("hibernate.physical_naming_strategy",
                "org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy"));
        fabrica.afterPropertiesSet();
        try {
            var emf = fabrica.getObject();
            var em = SharedEntityManagerCreator.createSharedEntityManager(emf);
            var repos = new JpaRepositoryFactory(em);
            var quadras = repos.getRepository(QuadraRepository.class);
            var reservas = repos.getRepository(ReservaRepository.class);
            var horarios = repos.getRepository(DisponibilidadeRepository.class);
            var usuarios = repos.getRepository(UsuarioRepository.class);
            var servico = new ArenaService(repos.getRepository(LogArenaRepository.class),
                    repos.getRepository(ArenaRepository.class), repos.getRepository(ArenaStatusRepository.class));
            new TransactionTemplate(new JpaTransactionManager(emf)).executeWithoutResult(tx -> {
                tx.setRollbackOnly();
                var global = usuarios.findById(4L).orElseThrow();
                var destino = usuarios.buscarPorIdComBloqueio(2L).orElseThrow();
                destino.setStatus(repos.getRepository(UsuarioStatusRepository.class)
                        .findByDescricaoIgnoreCase("Ativo").orElseThrow());
                assertEquals(2, usuarios.findByPerfilIgnoreCaseOrderByNomeAscIdAsc("Administrador").size());
                assertEquals(2, reservas.contarReservasPendentesPorAdministrador(4L));
                assertEquals(1, reservas.contarReservasPendentesPorAdministrador(1L));
                assertEquals(5, quadras.listarParaAgenda(4L).size());
                assertTrue(horarios.listarDisponiveisPorAdministrador(4L).isEmpty());
                servico.transferir(11L, global, destino, 1L);
                servico.situacao(11L, global, false);
                em.flush();
                assertEquals(0, reservas.contarReservasPendentesPorAdministrador(1L));
                assertEquals(2, reservas.contarReservasPendentesPorAdministrador(2L));
                assertEquals(208, reservas.count());
                assertEquals(2, repos.getRepository(LogArenaRepository.class).count());
            });
        } finally {
            fabrica.destroy();
        }
    }

    @Test void superAdminConsolidaSemDuplicarReservasOuExporCredenciais() {
        var usuarios = mock(UsuarioRepository.class);
        var global = new Usuario();
        global.setId(4L);
        global.setPerfil("SuperAdmin");
        when(usuarios.findById(4L)).thenReturn(Optional.of(global));
        var jdbc = new NamedParameterJdbcTemplate(fonteTeste);
        var painel = new AcompanhamentoReservaController(jdbc, usuarios, null, null, null);
        var token = jwt(4);
        assertEquals(3, ((List<?>)painel.opcoes(token).get("arenas")).size());
        assertEquals(3, ((List<?>)painel.resumo(token, null).get("arenas")).size());
        assertEquals(208, ((Financeiro)painel.relatorio(token,TODOS,0,false,false).get("indicadores")).total());
        var filtro = new Filtros(null,null,null,null,null,null,null,null,2L);
        assertEquals(3, ((Financeiro)painel.relatorio(token,filtro,0,false,false).get("indicadores")).total());
        assertEquals("Sul", painel.detalhesAdmin(206L,token).get("arena"));
        var financeiro = new FinanceiroGlobalController(jdbc, usuarios);
        var dashboard = financeiro.dashboard(token);
        assertEquals(208, ((Number)((Map<?,?>)dashboard.get("reservas")).get("total")).intValue());
        var pagamentos = financeiro.pagamentos(token,11L,null,null,null,0);
        assertEquals(2, ((List<?>)pagamentos.get("itens")).size());
        assertEquals(5, ((Number)((Map<?,?>)pagamentos.get("resumo")).get("recebidas")).intValue());
        assertEquals(1, ((List<?>)financeiro.pagamentos(token,null,null,null,"Aprovado",0).get("itens")).size());
        assertFalse(financeiro.detalhe(token,1L).containsKey("qr_code_pix"));
    }

    private List<Long> ids(Map<String,Object> resposta) {
        return ((List<?>) resposta.get("registros")).stream()
                .map(r -> ((Number)((Map<?,?>)r).get("id")).longValue()).toList();
    }

    @Test void desempataPorId() {
        var encontrados = new ArrayList<Long>();
        for (int i=1; i<=3; i++) encontrados.addAll(ids(api.lista(ADMIN,TODOS,"Próximas","",i,100)));
        assertEquals(LongStream.rangeClosed(1,203).boxed().toList(), encontrados);
    }

    @Test void abasEHistorico() {
        var pendentes = api.lista(ADMIN,TODOS,"Pendentes","#204",1,12);
        assertEquals(List.of(204L),ids(pendentes));
        assertEquals(List.of(205L),ids(api.lista(ADMIN,TODOS,"Histórico","",1,12)));
    }

    @Test void filtrosCombinados() {
        var dia = LocalDate.of(2099,1,1);
        var filtros = new Filtros(dia,dia,11L,21L,"Jo","Confirmada","Aprovado","PIX");
        assertEquals(List.of(1L),ids(api.lista(ADMIN,filtros,"Próximas","futebol",1,12)));
        assertEquals(List.of(1L),ids(api.relatorio(ADMIN,filtros,0,false,true)));
    }

    @Test void isolaAdministradores() {
        var outro = new Filtros(null,null,12L,22L,null,null,null,null);
        assertTrue(ids(api.lista(ADMIN,outro,"Próximas","",1,12)).isEmpty());
        assertTrue(ids(api.relatorio(ADMIN,outro,0,true,true)).isEmpty());
        assertEquals(List.of(206L),ids(api.lista(jwt(2),TODOS,"Próximas","",1,12)));
    }

    @Test void rejeitaPaginaInvalida() {
        for (int tamanho : List.of(0,101)) {
            assertEquals(400,assertThrows(ResponseStatusException.class,
                    () -> api.lista(ADMIN,TODOS,"Próximas","",1,tamanho)).getStatusCode().value());
        }
    }

    @Test void bloqueiaExcessoSemAfetarConsulta() {
        api.configurarLimite(204);
        assertThrows(AcompanhamentoReservaController.ExportacaoExcedida.class,
                () -> api.relatorio(ADMIN,TODOS,0,true,true));
        assertEquals(422,api.limiteExcedido().getStatus());
        assertEquals(25,ids(api.relatorio(ADMIN,TODOS,0,true,false)).size());
    }

    @Test void exportaDoisLotesNoLimite() {
        api.configurarLimite(205);
        var tudo = api.relatorio(ADMIN,TODOS,0,true,true);
        var pagina = api.relatorio(ADMIN,TODOS,1,true,false);
        assertEquals(205,new HashSet<>(ids(tudo)).size());
        assertEquals(ids(pagina),ids(tudo).subList(25,50));
        assertEquals(pagina.get("indicadores"),tudo.get("indicadores"));
        assertEquals(5,((Financeiro)tudo.get("indicadores")).taxasRecebidas().intValue());
    }

    @Test void validaConfiguracao() {
        assertThrows(IllegalArgumentException.class, () -> api.configurarLimite(0));
        assertThrows(IllegalArgumentException.class, () -> api.configurarLimite(5001));
    }

    private long consultas() {
        return mockingDetails(conexao).getInvocations().stream()
                .filter(i -> i.getMethod().getName().equals("prepareStatement")).count();
    }

    @Test void estruturaNaoMultiplicaArenasNemContaExcluidas() {
        var painel = api.resumo(ADMIN,null);
        assertEquals(new Estrutura(2,1,1,4,2,1,1),painel.get("estrutura"));
        assertEquals(2,((List<?>)painel.get("arenas")).size());
        assertEquals(4,consultas());
    }

    @Test void escopoDaArenaLimitaEstruturaEAgenda() {
        var norte = api.resumo(ADMIN,13L);
        assertEquals(new Estrutura(1,0,1,3,1,1,1),norte.get("estrutura"));
        assertTrue(((List<?>)norte.get("proximas")).isEmpty());
        var sul = api.resumo(ADMIN,12L);
        assertEquals(0,((Estrutura)sul.get("estrutura")).arenas());
        assertEquals(0,((Reservas)sul.get("indicadores")).pendentes());
    }

    @Test void pendenciasIndependemDaSemana() {
        var painel = api.resumo(ADMIN,null);
        var indicadores = (Reservas)painel.get("indicadores");
        assertEquals(203,indicadores.proximas());
        assertEquals(1,indicadores.pendentes());
        assertEquals(5,((List<?>)painel.get("proximas")).size());
        assertEquals(0,indicadores.hoje());
    }

    @Test void semanaNaoSomaCanceladas() {
        var indicadores = (Reservas)api.resumoRelatorio(jwt(2)).get("indicadores");
        assertEquals(1,indicadores.hoje());
        assertEquals(7,indicadores.semana().size());
        assertEquals(1,indicadores.semana().stream().mapToLong(d -> d.total()).sum());
    }

    @Test void resumoSemConsultasPorQuadra() {
        var resumo = api.resumoRelatorio(ADMIN);
        assertEquals(2,consultas());
        var tarifas = (List<?>)resumo.get("tarifas");
        assertEquals(4,tarifas.size());
        assertTrue(tarifas.stream().noneMatch(t -> "Sul".equals(((Map<?,?>)t).get("nomeArena"))));
        assertEquals(api.resumo(ADMIN,null).get("indicadores"),resumo.get("indicadores"));
    }

    @Test void resumoDeOutroAdministrador() {
        var tarifas = (List<?>)api.resumoRelatorio(jwt(2)).get("tarifas");
        assertEquals(1,tarifas.size());
        assertEquals("Sul",((Map<?,?>)tarifas.get(0)).get("nomeArena"));
    }

    @Test void paginaNaoRecalculaFinanceiro() {
        var primeira = api.relatorio(ADMIN,TODOS,0,true,false);
        assertEquals(2,consultas());
        clearInvocations(conexao);
        var segunda = api.paginaRelatorio(ADMIN,TODOS,1,true);
        assertEquals(1,consultas());
        assertFalse(segunda.containsKey("indicadores"));
        assertTrue(Collections.disjoint(ids(primeira),ids(segunda)));
        assertEquals(ids(api.relatorio(ADMIN,TODOS,1,true,false)),ids(segunda));
    }

    @Test void novaPaginaMantemFiltrosEIsolamento() {
        var filtros = new Filtros(null,null,11L,21L,"Jo","Confirmada","Aprovado","PIX");
        assertEquals(List.of(1L),ids(api.paginaRelatorio(ADMIN,filtros,0,false)));
        assertTrue(ids(api.paginaRelatorio(jwt(2),filtros,0,false)).isEmpty());
    }

    @Test void tentativaPendenteNaoDuplicaPagamento() {
        var financeiro = (Financeiro)api.relatorio(ADMIN,TODOS,0,false,false).get("indicadores");
        assertEquals(205,financeiro.total());
        assertEquals(10250,financeiro.locacoesPrevistas().intValueExact());
        assertEquals(5,financeiro.taxasRecebidas().intValueExact());
    }
}
