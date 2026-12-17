package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.model.*;
import com.locasport.LocaSport.repository.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.Map;
import java.util.concurrent.*;
import java.util.function.Supplier;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

@EnabledIfEnvironmentVariable(named = "LOCASPORT_MYSQL_P17_ISOLADO", matches = "true")
class TarifaConcorrenciaMySqlTest {
    @Test
    void serializaEscritasEAReservaObservaATarifaConfirmada() throws Exception {
        var fonte = new DriverManagerDataSource(
                "jdbc:mysql://127.0.0.1:33388/locasport_p17_teste?sslMode=DISABLED", "root", "");
        Flyway.configure().dataSource(fonte).load().migrate();
        var fabrica = new LocalContainerEntityManagerFactoryBean();
        fabrica.setDataSource(fonte);
        fabrica.setPackagesToScan("com.locasport.LocaSport.model", "com.locasport.LocaSport.Service");
        fabrica.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        fabrica.setJpaPropertyMap(Map.of("hibernate.hbm2ddl.auto", "validate",
                "hibernate.physical_naming_strategy", "org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy"));
        fabrica.afterPropertiesSet();
        try {
            var banco = new JdbcTemplate(fonte);
            banco.update("INSERT INTO usuario(id,email,perfil,tentativas_login) VALUES (101,'p17-admin@example.invalid','Administrador',0),(102,'p17-cliente@example.invalid','Cliente',0)");
            banco.update("INSERT INTO arena(id,administrador_id,status_id,percentual_taxa_reserva) SELECT 103,101,id,15 FROM arena_status WHERE descricao='Ativa'");
            banco.update("INSERT INTO quadra(id,arena_id) VALUES (104,103)");
            var emf = fabrica.getObject();
            var transacao = new TransactionTemplate(new JpaTransactionManager(emf));
            transacao.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
            var repos = new JpaRepositoryFactory(SharedEntityManagerCreator.createSharedEntityManager(emf));
            var quadras = repos.getRepository(QuadraRepository.class);
            var tarifas = new TarifaService(repos.getRepository(TarifaRepository.class),
                    repos.getRepository(LogTarifaRepository.class), quadras);
            var reservas = new ReservaService(repos.getRepository(ReservaRepository.class),
                    repos.getRepository(LogReservaRepository.class), tarifas, mock(DisponibilidadeService.class),
                    repos.getRepository(ReservaStatusRepository.class), quadras, mock(PagamentoRepository.class),
                    mock(LogPagamentoRepository.class), mock(BloqueioQuadraService.class),
                    Clock.fixed(Instant.parse("2029-01-01T00:00:00Z"), ZoneOffset.UTC), mock(CancelamentoService.class));
            var admin = usuario(101L, "Administrador");
            var cliente = usuario(102L, "Cliente");

            var duplicata = assertThrows(ExecutionException.class, () -> concorrer(transacao,
                    () -> tarifas.salvar(tarifa(8, 10, "80.00"), admin),
                    () -> tarifas.salvar(tarifa(8, 10, "90.00"), admin)));
            assertEquals(HttpStatus.CONFLICT,
                    assertInstanceOf(ResponseStatusException.class, duplicata.getCause()).getStatusCode());
            Long id = banco.queryForObject("SELECT id FROM tarifa WHERE quadra_id=104", Long.class);
            var contida = assertThrows(ResponseStatusException.class, () -> transacao.execute(tx ->
                    tarifas.salvar(tarifa(9, 10, "90.00"), admin)));
            assertEquals(HttpStatus.CONFLICT, contida.getStatusCode());
            Long adjacente = transacao.execute(tx -> tarifas.salvar(tarifa(10, 12, "90.00"), admin).getId());
            transacao.executeWithoutResult(tx -> tarifas.excluir(adjacente, admin));
            transacao.executeWithoutResult(tx -> tarifas.salvar(tarifa(10, 12, "95.00"), admin));

            Reserva reserva = concorrer(transacao, () -> tarifas.atualizar(id, tarifa(8, 10, "120.00"), admin),
                    () -> reservas.salvar(reserva(), cliente));
            assertEquals(new BigDecimal("120.00"), reserva.getValor());
            var repoReservas = repos.getRepository(ReservaRepository.class);
            var dia = reserva.getData();
            assertEquals(java.util.List.of(new com.locasport.LocaSport.dto.ReservasPorDiaResponse(dia, 1L)),
                    repoReservas.contarReservasPorDiaNaSemana(admin.getId(), dia, dia.plusDays(6)));
            assertTrue(repoReservas.contarReservasPorDiaNaSemana(201L, dia, dia.plusDays(6)).isEmpty());
            banco.update("""
                    INSERT INTO pagamento(reserva_id, status_id, valor_total, valor_taxa,
                        valor_restante, percentual_taxa, aprovacao_simulada)
                    SELECT ?, id, 120.00, 18.00, 102.00, 15.00, b'0'
                    FROM pagamento_status WHERE descricao = 'Pendente'
                    """, reserva.getId());
            transacao.executeWithoutResult(tx -> tarifas.atualizar(id, tarifa(8, 10, "150.00"), admin));
            assertEquals(new BigDecimal("120.00"), banco.queryForObject(
                    "SELECT valor FROM reserva WHERE id=?", BigDecimal.class, reserva.getId()));
            assertEquals(new BigDecimal("18.00"), banco.queryForObject(
                    "SELECT valor_taxa_registrado FROM reserva WHERE id=?", BigDecimal.class, reserva.getId()));
            assertEquals(new BigDecimal("120.00"), banco.queryForObject(
                    "SELECT valor_total FROM pagamento WHERE reserva_id=?", BigDecimal.class, reserva.getId()));
            assertEquals(new BigDecimal("18.00"), banco.queryForObject(
                    "SELECT valor_taxa FROM pagamento WHERE reserva_id=?", BigDecimal.class, reserva.getId()));
            verificarFaixasAtomicas(banco, transacao, repos, quadras, tarifas, admin);
        } finally {
            fabrica.destroy();
        }
    }

    private void verificarFaixasAtomicas(JdbcTemplate banco, TransactionTemplate transacao,
            JpaRepositoryFactory repos, QuadraRepository quadras, TarifaService tarifas, Usuario admin) {
        var horarios = repos.getRepository(DisponibilidadeRepository.class);
        var disponibilidade = new DisponibilidadeService(horarios,
                repos.getRepository(LogDisponibilidadeRepository.class), quadras);
        var faixas = new FaixaQuadraService(disponibilidade, tarifas, quadras, horarios,
                repos.getRepository(TarifaRepository.class));
        var inicio = LocalTime.of(14, 0);
        var fim = LocalTime.of(16, 0);
        var faixa = new FaixaQuadraService.Faixa(DiaSemana.TERCA_FEIRA, inicio, fim, new BigDecimal("80.00"));
        banco.update("""
                INSERT INTO disponibilidade (quadra_id,dia_semana,hora_inicio,hora_fim,disponivel,fl_ativo)
                VALUES (104,'QUARTA_FEIRA','14:00','16:00',b'1',b'1')
                """);
        verificarIsolamento(banco, disponibilidade, admin);
        var quarta = new FaixaQuadraService.Faixa(DiaSemana.QUARTA_FEIRA, inicio, fim, new BigDecimal("90.00"));
        Long logsTarifa = contar(banco, "log_tarifa");
        Long logsDisponibilidade = contar(banco, "log_disponibilidade");
        var erro = assertThrows(ResponseStatusException.class, () ->
                transacao.executeWithoutResult(tx -> faixas.criar(104L, java.util.List.of(faixa, quarta), admin)));
        assertEquals(HttpStatus.CONFLICT, erro.getStatusCode());
        assertEquals(0L, banco.queryForObject("SELECT COUNT(*) FROM tarifa WHERE dia_semana IN ('TERCA_FEIRA','QUARTA_FEIRA')", Long.class));
        assertEquals(0L, banco.queryForObject("SELECT COUNT(*) FROM disponibilidade WHERE dia_semana='TERCA_FEIRA'", Long.class));
        assertEquals(logsTarifa, contar(banco, "log_tarifa"));
        assertEquals(logsDisponibilidade, contar(banco, "log_disponibilidade"));

        transacao.executeWithoutResult(tx -> faixas.criar(104L, java.util.List.of(faixa), admin));
        Long id = banco.queryForObject("SELECT id FROM disponibilidade WHERE dia_semana='TERCA_FEIRA'", Long.class);
        assertThrows(ResponseStatusException.class, () ->
                transacao.executeWithoutResult(tx -> faixas.atualizar(104L, id, quarta, admin)));
        assertEquals(new BigDecimal("80.00"), banco.queryForObject(
                "SELECT valor FROM tarifa WHERE dia_semana='TERCA_FEIRA'", BigDecimal.class));
        assertEquals("TERCA_FEIRA", banco.queryForObject("SELECT dia_semana FROM disponibilidade WHERE id=?", String.class, id));
        transacao.executeWithoutResult(tx -> faixas.excluir(104L, id, admin));
        assertEquals(0L, banco.queryForObject("SELECT COUNT(*) FROM tarifa WHERE dia_semana='TERCA_FEIRA' AND fl_ativo=1", Long.class));
        assertEquals(0L, banco.queryForObject("SELECT COUNT(*) FROM disponibilidade WHERE id=? AND fl_ativo=1", Long.class, id));
    }

    private void verificarIsolamento(JdbcTemplate banco, DisponibilidadeService servico, Usuario admin) {
        banco.update("INSERT INTO usuario(id,email,perfil,tentativas_login) VALUES (201,'admin2@example.invalid','Administrador',0)");
        banco.update("INSERT INTO arena(id,administrador_id,status_id,percentual_taxa_reserva) SELECT 203,201,id,15 FROM arena_status WHERE descricao='Ativa'");
        banco.update("INSERT INTO quadra(id,arena_id) VALUES (204,203)");
        banco.update("""
                INSERT INTO disponibilidade (quadra_id,dia_semana,hora_inicio,hora_fim,disponivel,fl_ativo)
                VALUES (204,'SABADO','10:00','11:00',1,1),
                       (104,'SABADO','11:00','12:00',0,1),
                       (104,'SABADO','12:00','13:00',1,0)
                """);
        assertEquals(java.util.List.of(104L), servico.listarDisponibilidades(admin).stream()
                .map(d -> d.getQuadra().getId()).toList());
        assertEquals(java.util.List.of(204L), servico.listarDisponibilidades(usuario(201L, "Administrador")).stream()
                .map(d -> d.getQuadra().getId()).toList());
    }

    private Long contar(JdbcTemplate banco, String tabela) {
        return banco.queryForObject("SELECT COUNT(*) FROM " + tabela, Long.class);
    }

    private <T> T concorrer(TransactionTemplate transacao, Runnable primeira, Supplier<T> segunda)
            throws Exception {
        var gravou = new CountDownLatch(1);
        var iniciou = new CountDownLatch(1);
        var liberar = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var inicial = executor.submit(() -> transacao.executeWithoutResult(tx -> {
                primeira.run();
                gravou.countDown();
                aguardar(liberar);
            }));
            try {
                aguardar(gravou);
                var concorrente = executor.submit(() -> transacao.execute(tx -> {
                    iniciou.countDown();
                    return segunda.get();
                }));
                aguardar(iniciou);
                assertThrows(TimeoutException.class, () -> concorrente.get(200, TimeUnit.MILLISECONDS));
                liberar.countDown();
                inicial.get(10, TimeUnit.SECONDS);
                return concorrente.get(10, TimeUnit.SECONDS);
            } finally {
                liberar.countDown();
            }
        }
    }

    private static void aguardar(CountDownLatch sinal) {
        try {
            assertTrue(sinal.await(10, TimeUnit.SECONDS));
        } catch (InterruptedException erro) {
            Thread.currentThread().interrupt();
            throw new AssertionError(erro);
        }
    }

    private static Usuario usuario(Long id, String perfil) {
        var usuario = new Usuario();
        usuario.setId(id);
        usuario.setPerfil(perfil);
        return usuario;
    }

    private static Quadra quadra() {
        var quadra = new Quadra();
        quadra.setId(104L);
        return quadra;
    }

    private static Tarifa tarifa(int inicio, int fim, String valor) {
        var tarifa = new Tarifa();
        tarifa.setQuadra(quadra());
        tarifa.setDiaSemana(DiaSemana.SEGUNDA_FEIRA);
        tarifa.setHora_Inicio(LocalTime.of(inicio, 0));
        tarifa.setHoraFim(LocalTime.of(fim, 0));
        tarifa.setValor(new BigDecimal(valor));
        return tarifa;
    }

    private static Reserva reserva() {
        var reserva = new Reserva();
        reserva.setQuadra(quadra());
        reserva.setData(LocalDate.of(2030, 1, 7));
        reserva.setHora_Inicio(LocalTime.of(8, 0));
        reserva.setHora_Fim(LocalTime.of(9, 0));
        return reserva;
    }
}
