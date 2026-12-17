package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.controller.AcompanhamentoReservaController;
import com.locasport.LocaSport.dto.IndicadoresPainel.Financeiro;
import com.locasport.LocaSport.model.*;
import com.locasport.LocaSport.repository.*;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ExecutionException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named = "LOCASPORT_MYSQL_P052_ISOLADO", matches = "true")
class PagamentoConcorrenciaMySqlTest {
    private static final BigDecimal TAXA = new BigDecimal("15.00");

    @Test
    void confirmaUmaVezEmMySqlESeparaExcedenteNosRelatorios() throws Exception {
        var fonte = new DriverManagerDataSource(
                "jdbc:mysql://127.0.0.1:33382/locasport_p052_teste?createDatabaseIfNotExist=true", "root", "");
        var fabrica = new LocalContainerEntityManagerFactoryBean();
        fabrica.setDataSource(fonte);
        fabrica.setPackagesToScan("com.locasport.LocaSport.model", "com.locasport.LocaSport.Service");
        fabrica.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        fabrica.setJpaPropertyMap(Map.of("hibernate.hbm2ddl.auto", "create-drop",
                "hibernate.physical_naming_strategy", "org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy"));
        fabrica.afterPropertiesSet();
        try {
            var emf = fabrica.getObject();
            var transacao = new TransactionTemplate(new JpaTransactionManager(emf));
            var em = SharedEntityManagerCreator.createSharedEntityManager(emf);
            var repositorios = new JpaRepositoryFactory(em);
            var pagamentos = repositorios.getRepository(PagamentoRepository.class);
            var reservas = repositorios.getRepository(ReservaRepository.class);
            var statusPagamento = repositorios.getRepository(PagamentoStatusRepository.class);
            var statusReserva = repositorios.getRepository(ReservaStatusRepository.class);
            var logsPagamento = repositorios.getRepository(LogPagamentoRepository.class);
            var logsReserva = repositorios.getRepository(LogReservaRepository.class);
            var usuarios = repositorios.getRepository(UsuarioRepository.class);
            var banco = new JdbcTemplate(fonte);
            var cancelamentos = spy(new CancelamentoService(reservas, statusReserva, pagamentos, logsReserva,
                    logsPagamento, banco, java.time.Clock.systemUTC()));
            doNothing().when(cancelamentos).notificarConfirmacao(any(Reserva.class), eq(false));
            doNothing().when(cancelamentos).notificarEstorno(any(), anyString(), anyString(), anyString());
            var mercadoPago = mock(MercadoPagoService.class);
            var servico = new PagamentoService(pagamentos, logsPagamento, statusPagamento, reservas, statusReserva, logsReserva, mercadoPago);
            ReflectionTestUtils.setField(servico, "cancelamentos", cancelamentos);
            var cenario = transacao.execute(tx -> prepararDados(em));
            var primeiraComLock = new CountDownLatch(1);
            var segundaIniciada = new CountDownLatch(1);
            var segundaConsultouProvedor = new CountDownLatch(1);
            var liberarPrimeira = new CountDownLatch(1);
            when(mercadoPago.consultarOrder("ORD-A")).thenAnswer(chamada -> {
                primeiraComLock.countDown();
                assertTrue(liberarPrimeira.await(10, TimeUnit.SECONDS));
                return order("ORD-A", "PAY-A", cenario.primeiro());
            });
            when(mercadoPago.consultarOrder("ORD-B")).thenAnswer(chamada -> {
                segundaConsultouProvedor.countDown();
                return order("ORD-B", "PAY-B", cenario.segundo());
            });

            try (var executor = Executors.newFixedThreadPool(2)) {
                var primeira = executor.submit(() -> transacao.execute(
                        tx -> servico.processarOrderMercadoPago("ORD-A").getId()));
                try {
                    assertTrue(primeiraComLock.await(10, TimeUnit.SECONDS));
                    var segunda = executor.submit(() -> transacao.execute(tx -> {
                        segundaIniciada.countDown();
                        return servico.processarOrderMercadoPago("ORD-B").getId();
                    }));
                    assertTrue(segundaIniciada.await(5, TimeUnit.SECONDS));
                    assertFalse(segundaConsultouProvedor.await(300, TimeUnit.MILLISECONDS));
                    liberarPrimeira.countDown();
                    assertEquals(cenario.primeiro(), primeira.get(10, TimeUnit.SECONDS));
                    assertEquals(cenario.segundo(), segunda.get(10, TimeUnit.SECONDS));
                } finally {
                    liberarPrimeira.countDown();
                }
            }

            transacao.executeWithoutResult(tx -> {
                assertEquals(List.of(cenario.primeiro()), pagamentos.buscarQuitacoesComBloqueio(cenario.reserva()));
                assertEquals(1L, banco.queryForObject("SELECT COUNT(*) FROM pagamento_operacao", Long.class));
                assertTrue(logsPagamento.existsByPagamento_IdAndAcaoIn(cenario.segundo(),
                        List.of(CancelamentoService.PAGAMENTO_EXCEDENTE)));
            });
            verify(cancelamentos).notificarConfirmacao(any(Reserva.class), eq(false));
            verificarRelatorio(fonte, usuarios, cenario.admin(), TAXA, BigDecimal.ZERO);

            transacao.executeWithoutResult(tx -> {
                var segundo = pagamentos.findById(cenario.segundo()).orElseThrow();
                segundo.setDataEstorno(java.time.LocalDateTime.now());
                segundo.setStatus(statusPagamento.findByDescricaoIgnoreCase("Estornado").orElseThrow());
            });
            verificarRelatorio(fonte, usuarios, cenario.admin(), BigDecimal.ZERO, TAXA);
            verificarRecuperacaoPix(em, transacao, pagamentos, reservas, statusPagamento, statusReserva,
                    logsPagamento, logsReserva, cancelamentos);
            verificarCorridaDaExpiracao(em, transacao, pagamentos, reservas, statusPagamento, statusReserva,
                    logsPagamento, logsReserva, banco);
        } finally {
            fabrica.destroy();
        }
    }

    private static void verificarCorridaDaExpiracao(EntityManager em, TransactionTemplate tx,
            PagamentoRepository pagamentos, ReservaRepository reservas, PagamentoStatusRepository statusPagamento,
            ReservaStatusRepository statusReserva, LogPagamentoRepository logsPagamento,
            LogReservaRepository logsReserva, JdbcTemplate banco) throws Exception {
        var relogio = Clock.fixed(Instant.parse("2026-11-26T17:40:00Z"), ZoneOffset.UTC);
        var prazo = LocalDateTime.ofInstant(relogio.instant(), ZoneOffset.UTC).minusMinutes(1);
        var cancelamentos = spy(new CancelamentoService(reservas, statusReserva, pagamentos, logsReserva,
                logsPagamento, banco, relogio));
        doNothing().when(cancelamentos).notificarConfirmacao(any(Reserva.class), eq(false));
        var mercadoPago = mock(MercadoPagoService.class);
        var servico = servicoPix(tx, pagamentos, reservas, statusPagamento, statusReserva,
                logsPagamento, logsReserva, mercadoPago, cancelamentos);
        ReflectionTestUtils.setField(servico, "relogio", relogio);
        var servicoReservas = new ReservaService(reservas, logsReserva, null, null, statusReserva, null,
                pagamentos, logsPagamento, null, relogio, cancelamentos);
        ReflectionTestUtils.setField(servicoReservas, "conciliacaoPagamentos", servico);
        ReflectionTestUtils.setField(servicoReservas, "transacao", tx);
        var scheduler = new ReservaExpiracaoScheduler(servicoReservas, servico);
        var cobranca = tx.execute(ignorado -> {
            var reserva = new Reserva();
            reserva.setDataExpiracao(prazo);
            reserva.setStatus(statusReserva.findByDescricaoIgnoreCase("Pendente").orElseThrow());
            em.persist(reserva);
            var pendente = statusPagamento.findByDescricaoIgnoreCase("Pendente").orElseThrow();
            return criarPix(em, reserva, pendente, "ORD-EXPIRACAO", "PAY-EXPIRACAO");
        });
        var order = new HashMap<>(order("ORD-EXPIRACAO", "PAY-EXPIRACAO", cobranca));
        var meio = Map.of("id", "pix", "type", "bank_transfer");
        order.put("transactions", Map.of("payments", List.of(Map.of("id", "PAY-EXPIRACAO", "status", "processed",
                "status_detail", "accredited", "amount", "15.00", "reference_id", "12345", "payment_method", meio))));
        when(mercadoPago.consultarAprovacao("12345", false, TAXA)).thenReturn(prazo.minusSeconds(1));

        var schedulerConsultou = new CountDownLatch(1);
        var liberarConsulta = new CountDownLatch(1);
        var webhookIniciou = new CountDownLatch(1);
        var webhookConsultou = new CountDownLatch(1);
        when(mercadoPago.consultarOrder("ORD-EXPIRACAO")).thenAnswer(chamada -> {
            assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
            schedulerConsultou.countDown();
            assertTrue(liberarConsulta.await(10, TimeUnit.SECONDS));
            return order;
        }).thenAnswer(chamada -> {
            webhookConsultou.countDown();
            return order;
        });

        try (var executor = Executors.newFixedThreadPool(2)) {
            var expiracao = executor.submit(scheduler::verificarReservasExpiradas);
            try {
                assertTrue(schedulerConsultou.await(10, TimeUnit.SECONDS));
                var webhook = executor.submit(() -> tx.execute(ignorado -> {
                    webhookIniciou.countDown();
                    return servico.processarOrderMercadoPago("ORD-EXPIRACAO", false).getId();
                }));
                assertTrue(webhookIniciou.await(5, TimeUnit.SECONDS));
                assertTrue(webhookConsultou.await(5, TimeUnit.SECONDS));
                assertEquals(cobranca, webhook.get(5, TimeUnit.SECONDS));
                liberarConsulta.countDown();
                expiracao.get(10, TimeUnit.SECONDS);
                assertEquals(cobranca, webhook.get(10, TimeUnit.SECONDS));
            } finally {
                liberarConsulta.countDown();
            }
        }
        tx.executeWithoutResult(ignorado -> {
            Long reservaId = pagamentos.buscarReservaPorPagamento(cobranca).orElseThrow();
            assertEquals("Confirmada", RegistroLog.status(reservas.findById(reservaId).orElseThrow()));
            assertEquals(List.of(cobranca), pagamentos.buscarQuitacoesComBloqueio(reservaId));
            assertFalse(logsReserva.existsByReserva_IdAndAcao(reservaId, "ExpiracaoAutomatica"));
            assertEquals(0L, banco.queryForObject("SELECT COUNT(*) FROM pagamento_operacao WHERE pagamento_id = ?",
                    Long.class, cobranca));
        });
        verify(cancelamentos).notificarConfirmacao(any(Reserva.class), eq(false));
    }

    private static void verificarRecuperacaoPix(EntityManager em, TransactionTemplate tx,
            PagamentoRepository pagamentos, ReservaRepository reservas, PagamentoStatusRepository statusPagamento,
            ReservaStatusRepository statusReserva, LogPagamentoRepository logsPagamento,
            LogReservaRepository logsReserva, CancelamentoService cancelamentos) throws Exception {
        var mercadoPago = mock(MercadoPagoService.class);
        var primeiraInstancia = servicoPix(tx, pagamentos, reservas, statusPagamento, statusReserva,
                logsPagamento, logsReserva, mercadoPago, cancelamentos);
        Reserva reserva = tx.execute(ignorado -> {
            var cliente = new Usuario();
            cliente.setPerfil("Cliente");
            cliente.setEmail("fixture@example.com");
            em.persist(cliente);
            var arena = new Arena();
            arena.setPercentualTaxaReserva(TAXA);
            em.persist(arena);
            var quadra = new Quadra();
            quadra.setArena(arena);
            em.persist(quadra);
            var r = new Reserva();
            r.setUsuario(cliente);
            r.setQuadra(quadra);
            r.setValor(new BigDecimal("100.00"));
            r.setDataExpiracao(com.locasport.LocaSport.config.HorarioLocaSport.agoraUtc().plusMinutes(20));
            r.setStatus(statusReserva.findByDescricaoIgnoreCase("Pendente").orElseThrow());
            em.persist(r);
            return r;
        });
        var requisicao = new Pagamento();
        requisicao.setReserva(reserva);
        requisicao.setMetodoPagamento("PIX");
        var enviou = new CountDownLatch(1);
        var liberar = new CountDownLatch(1);
        when(mercadoPago.criarOrderPix(anyLong(), eq(TAXA), eq("fixture@example.com"), anyString()))
                .thenAnswer(c -> {
                    assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
                    enviou.countDown();
                    assertTrue(liberar.await(10, TimeUnit.SECONDS));
                    throw new ResourceAccessException("resposta perdida");
                });
        Pagamento tentativa;
        try (var executor = Executors.newFixedThreadPool(2)) {
            var primeira = executor.submit(() -> primeiraInstancia.salvar(requisicao, reserva.getUsuario()));
            try {
                assertTrue(enviou.await(8, TimeUnit.SECONDS));
                tentativa = tx.execute(ignorado -> pagamentos.findByReserva_IdOrderByIdDesc(reserva.getId()).getFirst());
                assertNull(tentativa.getMercadoPagoOrderId());
                var concorrente = executor.submit(() -> primeiraInstancia.salvar(requisicao, reserva.getUsuario()));
                var erro = assertThrows(ExecutionException.class, () -> concorrente.get(5, TimeUnit.SECONDS));
                assertInstanceOf(ResponseStatusException.class, erro.getCause());
            } finally {
                liberar.countDown();
            }
            assertInstanceOf(ResourceAccessException.class,
                    assertThrows(ExecutionException.class, () -> primeira.get(5, TimeUnit.SECONDS)).getCause());
        }

        var novaInstancia = servicoPix(tx, pagamentos, reservas, statusPagamento, statusReserva,
                logsPagamento, logsReserva, mercadoPago, cancelamentos);
        Long id = tentativa.getId();
        when(mercadoPago.buscarOrderPix(id, tentativa.getDataCriacao()))
                .thenAnswer(c -> java.util.Optional.of(orderPixRecuperado(id, "data-invalida")))
                .thenAnswer(c -> java.util.Optional.of(orderPixRecuperado(id, "")));
        assertThrows(java.time.format.DateTimeParseException.class, () -> novaInstancia.salvar(requisicao, reserva.getUsuario()));
        assertNull(tx.execute(ignorado -> pagamentos.findById(id).orElseThrow().getMercadoPagoOrderId()));
        Pagamento recuperado = novaInstancia.salvar(requisicao, reserva.getUsuario());
        assertEquals(id, recuperado.getId());
        assertEquals("ORD-RECUPERADA", recuperado.getMercadoPagoOrderId());
        assertEquals("PIX-RECUPERADO", recuperado.getQrCodePix());
        int total = tx.execute(ignorado -> pagamentos.findByReserva_IdOrderByIdDesc(reserva.getId()).size());
        assertEquals(1, total);
        verify(mercadoPago).criarOrderPix(id, TAXA, "fixture@example.com", "locasport-pagamento-" + id);
    }

    private static PagamentoService servicoPix(TransactionTemplate tx, PagamentoRepository pagamentos,
            ReservaRepository reservas, PagamentoStatusRepository statusPagamento, ReservaStatusRepository statusReserva,
            LogPagamentoRepository logsPagamento, LogReservaRepository logsReserva,
            MercadoPagoService mercadoPago, CancelamentoService cancelamentos) {
        var service = new PagamentoService(pagamentos, logsPagamento, statusPagamento, reservas, statusReserva,
                logsReserva, mercadoPago);
        ReflectionTestUtils.setField(service, "transacao", tx);
        ReflectionTestUtils.setField(service, "cancelamentos", cancelamentos);
        return service;
    }

    private static Map<String, Object> orderPixRecuperado(Long id, String expiracao) {
        return Map.of("id", "ORD-RECUPERADA", "external_reference", "locasport-pagamento-" + id,
                "status", "action_required", "total_amount", "15.00",
                "transactions", Map.of("payments", List.of(Map.of("id", "PAY-RECUPERADO", "amount", "15.00",
                        "date_of_expiration", expiracao, "payment_method",
                        Map.of("id", "pix", "type", "bank_transfer", "qr_code", "PIX-RECUPERADO")))));
    }

    private static void verificarRelatorio(DriverManagerDataSource fonte, UsuarioRepository usuarios, long admin,
            BigDecimal pendente, BigDecimal estornado) {
        var relatorio = new AcompanhamentoReservaController(new NamedParameterJdbcTemplate(fonte), usuarios,
                mock(NotificacaoClienteRepository.class), mock(ReservaRepository.class), mock(PagamentoRepository.class));
        var jwt = Jwt.withTokenValue("isolado").header("alg", "none").subject(String.valueOf(admin)).build();
        var filtros = new AcompanhamentoReservaController.Filtros(null, null, null, null, null, null, null, null);
        var indicadores = (Financeiro) relatorio.relatorio(jwt, filtros, 0, false, false).get("indicadores");
        assertEquals(0, TAXA.compareTo(indicadores.taxasRecebidas()));
        assertEquals(0, TAXA.compareTo(indicadores.recebimentosExcedentes()));
        assertEquals(0, pendente.compareTo(indicadores.estornosExcedentesPendentes()));
        assertEquals(0, estornado.compareTo(indicadores.estornosExcedentesConfirmados()));
    }

    private static Cenario prepararDados(EntityManager em) {
        var admin = new Usuario();
        admin.setPerfil("Administrador");
        admin.setEmail("admin-p052@example.invalid");
        em.persist(admin);
        var arena = new Arena();
        arena.setAdministrador(admin);
        em.persist(arena);
        var quadra = new Quadra();
        quadra.setArena(arena);
        em.persist(quadra);
        var pendenteReserva = new ReservaStatus();
        pendenteReserva.setDescricao("Pendente");
        em.persist(pendenteReserva);
        var confirmada = new ReservaStatus();
        confirmada.setDescricao("Confirmada");
        em.persist(confirmada);
        var reserva = new Reserva();
        reserva.setQuadra(quadra);
        reserva.setStatus(pendenteReserva);
        reserva.setData(java.time.LocalDate.now().plusDays(1));
        reserva.setHora_Inicio(java.time.LocalTime.NOON);
        reserva.setHora_Fim(java.time.LocalTime.of(13, 0));
        em.persist(reserva);
        var pendente = new PagamentoStatus();
        pendente.setDescricao("Pendente");
        em.persist(pendente);
        var aprovado = new PagamentoStatus();
        aprovado.setDescricao("Aprovado");
        em.persist(aprovado);
        var estornado = new PagamentoStatus();
        estornado.setDescricao("Estornado");
        em.persist(estornado);
        Long primeiro = criarPix(em, reserva, pendente, "ORD-A", "PAY-A");
        Long segundo = criarPix(em, reserva, pendente, "ORD-B", "PAY-B");
        return new Cenario(reserva.getId(), primeiro, segundo, admin.getId());
    }

    private static Long criarPix(EntityManager em, Reserva reserva, PagamentoStatus estado, String order, String transacao) {
        var pagamento = new Pagamento();
        pagamento.setReserva(reserva);
        pagamento.setStatus(estado);
        pagamento.setMetodoPagamento("PIX");
        pagamento.setMercadoPagoOrderId(order);
        pagamento.setMercadoPagoPaymentId(transacao);
        pagamento.setValorTotal(new BigDecimal("100.00"));
        pagamento.setPercentualTaxa(TAXA);
        pagamento.setValorTaxa(TAXA);
        pagamento.setValorRestante(new BigDecimal("85.00"));
        em.persist(pagamento);
        return pagamento.getId();
    }

    private static Map<String, Object> order(String id, String transacao, Long pagamento) {
        return Map.of("id", id, "external_reference", "locasport-pagamento-" + pagamento, "status", "processed",
                "status_detail", "accredited", "currency", "BRL", "total_amount", "15.00", "total_paid_amount", "15.00",
                "transactions", Map.of("payments", List.of(Map.of("id", transacao, "status", "processed",
                        "status_detail", "accredited", "amount", "15.00", "payment_method", Map.of("id", "pix", "type", "bank_transfer")))));
    }

    private record Cenario(long reserva, long primeiro, long segundo, long admin) {}

    @Entity
    @Table(name = "pagamento_operacao", uniqueConstraints = @UniqueConstraint(columnNames = {"pagamento_id", "operacao"}))
    static class OperacaoTeste {
        @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id;
        @Column(name = "pagamento_id") Long pagamentoId;
        String operacao;
        java.time.LocalDateTime proximaTentativa;
        @Column(columnDefinition = "boolean default false") boolean concluida;
    }

    @Entity
    @Table(name = "reserva_cancelamento")
    static class CancelamentoTeste {
        @Id Long reservaId;
        Long responsavelId;
        String motivo;
        java.time.LocalDateTime dataHora;
        String origem;
        Boolean direitoEstorno;
        BigDecimal valorRetido;
    }
}
