package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.repository.NotificacaoMercadoPagoRepository;
import com.locasport.LocaSport.repository.PagamentoRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.*;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="LOCASPORT_MYSQL_P25_ISOLADO", matches="true")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class TarefasMySqlTest {
    private final LocalContainerEntityManagerFactoryBean fabrica = new LocalContainerEntityManagerFactoryBean();
    private final LocalDateTime agora = LocalDateTime.parse("2026-11-26T17:40:00");
    private JdbcTemplate banco;
    private TransactionTemplate tx;
    private PagamentoRepository pagamentos;
    private NotificacaoMercadoPagoRepository inbox;

    @BeforeAll void iniciar() {
        var fonte = new DriverManagerDataSource(
                "jdbc:mysql://127.0.0.1:33388/locasport_p25_teste?createDatabaseIfNotExist=true&sslMode=DISABLED","root","");
        Flyway.configure().dataSource(fonte).load().migrate();
        banco = new JdbcTemplate(fonte);
        fabrica.setDataSource(fonte);
        fabrica.setPackagesToScan("com.locasport.LocaSport.model");
        fabrica.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        fabrica.setJpaPropertyMap(Map.of("hibernate.hbm2ddl.auto","validate",
                "hibernate.physical_naming_strategy","org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy"));
        fabrica.afterPropertiesSet();
        var emf = fabrica.getObject();
        tx = new TransactionTemplate(new JpaTransactionManager(emf));
        var repos = new JpaRepositoryFactory(SharedEntityManagerCreator.createSharedEntityManager(emf));
        pagamentos = repos.getRepository(PagamentoRepository.class);
        inbox = repos.getRepository(NotificacaoMercadoPagoRepository.class);
        banco.update("INSERT INTO reserva(id,status_pagamento,data_expiracao) VALUES (1,0,?)",agora);
        banco.update("""
            INSERT INTO pagamento(id,reserva_id,status_id,mercado_pago_order_id,percentual_taxa,valor_restante,valor_taxa,valor_total,aprovacao_simulada)
            WITH RECURSIVE seq(n) AS (SELECT 1 UNION ALL SELECT n+1 FROM seq WHERE n<33)
            SELECT n,1,(SELECT id FROM pagamento_status WHERE descricao='Pendente'),CONCAT('ORD-',n),10,45,5,50,0 FROM seq
            """);
        banco.update("""
            INSERT INTO pagamento_operacao(pagamento_id,operacao,tentativas,proxima_tentativa)
            VALUES (1,'CANCELAR',5,UTC_TIMESTAMP() - INTERVAL 1 DAY),(2,'CANCELAR',5,UTC_TIMESTAMP() + INTERVAL 1 DAY)
            """);
    }

    @AfterAll void fechar() { fabrica.destroy(); }

    @Test void limitaNoBancoEPulaCancelamentosJaEnfileirados() {
        var lote = PageRequest.of(0,30);
        var ids = pagamentos.buscarCobrancasParaExpirar(agora,0L,lote);
        assertEquals(30,ids.size());
        assertEquals(3L,ids.getFirst());
        assertEquals(List.of(33L),pagamentos.buscarCobrancasParaExpirar(agora,ids.getLast(),lote));
        assertTrue(pagamentos.buscarCobrancasParaExpirar(agora.minusSeconds(1),0L,lote).isEmpty());
    }

    @Test void revisaUltimaTentativaInterrompidaSemReenviar() {
        var scheduler = new OperacaoPagamentoScheduler(banco,tx,null,null,pagamentos,null,null,null,null,5,60,3600);
        scheduler.processar();
        scheduler.processar();
        assertEquals("REVISAO:INTERROMPIDA",banco.queryForObject(
                "SELECT ultimo_erro FROM pagamento_operacao WHERE pagamento_id=1",String.class));
        assertNull(banco.queryForObject("SELECT ultimo_erro FROM pagamento_operacao WHERE pagamento_id=2",String.class));
        assertEquals(10,banco.queryForObject("SELECT SUM(tentativas) FROM pagamento_operacao",Integer.class));
    }

    @Test void recuperaWebhooksInterrompidosEmLotes() {
        banco.update("""
            INSERT INTO webhook_mercado_pago(notificacao_id,order_id,recebida_em,tipo,estado_processamento,tentativas,disponivel_em)
            SELECT CONCAT('ev-',id),mercado_pago_order_id,?,'order','PROCESSANDO',10,? FROM pagamento
            """,agora,agora);
        for (int quantidade : List.of(30,3,0)) {
            int n = tx.execute(t -> inbox.encerrarInterrompidasSemTentativas(agora,10));
            assertEquals(quantidade,n);
        }
        assertEquals(33,banco.queryForObject("SELECT COUNT(*) FROM webhook_mercado_pago WHERE estado_processamento='FALHA_FINAL'",Integer.class));
    }
}
