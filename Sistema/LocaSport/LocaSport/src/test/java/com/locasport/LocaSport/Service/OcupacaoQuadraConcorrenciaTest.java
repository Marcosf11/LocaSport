package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.config.HorarioLocaSport;
import com.locasport.LocaSport.model.*;
import com.locasport.LocaSport.repository.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.*;
import java.util.concurrent.locks.ReentrantLock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

// Threads reais com repositórios simulados. O lock é liberado na fronteira
// que representa o fim da transação, sem depender de um servidor MySQL.
class OcupacaoQuadraConcorrenciaTest {
    private static final LocalTime INICIO = LocalTime.of(10, 0);
    private static final LocalTime FIM = LocalTime.of(11, 0);

    private final QuadraRepository quadras = mock(QuadraRepository.class);
    private final ReservaRepository reservas = mock(ReservaRepository.class);
    private final BloqueioQuadraRepository bloqueios = mock(BloqueioQuadraRepository.class);
    private final DisponibilidadeRepository horarios = mock(DisponibilidadeRepository.class);
    private final ReservaStatusRepository statusReserva = mock(ReservaStatusRepository.class);
    private final ArenaRepository arenas = mock(ArenaRepository.class);
    private final QuadraStatusRepository statusQuadra = mock(QuadraStatusRepository.class);
    private final TarifaService tarifas = mock(TarifaService.class);
    private final CancelamentoService cancelamentos = mock(CancelamentoService.class);
    private final LogQuadraRepository logsQuadra = mock(LogQuadraRepository.class);
    private final BloqueioQuadraService bloquear = new BloqueioQuadraService(bloqueios, quadras, reservas, logsQuadra, cancelamentos);
    private final DisponibilidadeService disponibilidade = new DisponibilidadeService(
            horarios, mock(LogDisponibilidadeRepository.class), quadras);
    private final ReservaService reservar = new ReservaService(reservas, mock(LogReservaRepository.class),
            tarifas, disponibilidade, statusReserva, quadras, mock(PagamentoRepository.class),
            mock(LogPagamentoRepository.class), bloquear, Clock.systemUTC(), cancelamentos);
    private final QuadraService interditar = new QuadraService(quadras, logsQuadra, arenas,
            statusQuadra, reservas, cancelamentos);
    private final Map<Long, ReentrantLock> locks = Map.of(1L, new ReentrantLock(), 2L, new ReentrantLock());
    private final Set<Long> reservasGravadas = ConcurrentHashMap.newKeySet();
    private final Set<Long> bloqueiosGravados = ConcurrentHashMap.newKeySet();
    private final LocalDate data = HorarioLocaSport.hoje().plusDays(2);
    private final Usuario administrador = new Usuario();
    private final Usuario cliente = new Usuario();
    private final QuadraStatus interditada = new QuadraStatus();
    private final CountDownLatch primeiraAntesDoCommit = new CountDownLatch(1);
    private final CountDownLatch liberarPrimeira = new CountDownLatch(1);
    private final CountDownLatch segundaPediuLock = new CountDownLatch(1);
    private final ThreadLocal<Boolean> segundaThread = ThreadLocal.withInitial(() -> false);

    @BeforeEach
    void preparar() throws InterruptedException {
        administrador.setId(1L);
        administrador.setPerfil("Administrador");
        cliente.setId(2L);
        cliente.setPerfil("Cliente");
        var arena = new Arena();
        arena.setId(1L);
        arena.setAdministrador(administrador);
        when(arenas.bloquear(1L)).thenReturn(Optional.of(arena));
        when(arenas.findById(1L)).thenReturn(Optional.of(arena));
        var ativa = new ArenaStatus();
        ativa.setDescricao("Ativa");
        arena.setStatus(ativa);
        arena.setPercentualTaxaReserva(BigDecimal.ZERO);
        var entidades = Map.of(1L, quadra(1L, arena), 2L, quadra(2L, arena));
        when(quadras.buscarPorIdComBloqueio(anyLong())).thenAnswer(chamada -> {
            long id = chamada.getArgument(0);
            if (segundaThread.get()) segundaPediuLock.countDown();
            assertTrue(locks.get(id).tryLock(5, TimeUnit.SECONDS));
            return Optional.of(entidades.get(id));
        });
        var pendente = new ReservaStatus();
        pendente.setDescricao("Pendente");
        when(statusReserva.findByDescricaoIgnoreCase("Pendente")).thenReturn(Optional.of(pendente));
        interditada.setId(9L);
        interditada.setDescricao("Interditada");
        when(statusQuadra.findById(9L)).thenReturn(Optional.of(interditada));
        when(quadras.save(any(Quadra.class))).thenAnswer(chamada -> chamada.getArgument(0));
        var horario = new Disponibilidade();
        horario.setHoraInicio(INICIO);
        horario.setHoraFim(FIM);
        when(horarios.buscarIntervalosDisponiveis(anyLong(), anyString())).thenReturn(List.of(horario));
        var tarifa = new Tarifa();
        tarifa.setDiaSemana(DiaSemana.valueOf(switch (data.getDayOfWeek()) {
            case MONDAY -> "SEGUNDA_FEIRA";
            case TUESDAY -> "TERCA_FEIRA";
            case WEDNESDAY -> "QUARTA_FEIRA";
            case THURSDAY -> "QUINTA_FEIRA";
            case FRIDAY -> "SEXTA_FEIRA";
            case SATURDAY -> "SABADO";
            case SUNDAY -> "DOMINGO";
        }));
        tarifa.setHora_Inicio(INICIO);
        tarifa.setHoraFim(FIM);
        tarifa.setValor(BigDecimal.TEN);
        when(tarifas.listarPorQuadraEDia(anyLong(), any())).thenReturn(List.of(tarifa));
        when(reservas.existeConflito(anyLong(), eq(data), eq(INICIO), eq(FIM))).thenAnswer(
                chamada -> reservasGravadas.contains(chamada.<Long>getArgument(0)));
        when(reservas.afetadasComBloqueio(anyLong(), eq(data), eq(INICIO), eq(FIM))).thenAnswer(chamada -> {
            Long id = chamada.getArgument(0);
            if (!reservasGravadas.contains(id)) return List.of();
            var afetada = reserva(id);
            afetada.setId(7L);
            afetada.setStatus(pendente);
            return List.of(afetada);
        });
        when(bloqueios.existeConflito(anyLong(), eq(data), eq(INICIO), eq(FIM))).thenAnswer(
                chamada -> bloqueiosGravados.contains(chamada.<Long>getArgument(0)));
        when(reservas.save(any(Reserva.class))).thenAnswer(chamada -> {
            Reserva reserva = chamada.getArgument(0);
            reservasGravadas.add(reserva.getQuadra().getId());
            return reserva;
        });
        when(bloqueios.save(any(BloqueioQuadra.class))).thenAnswer(chamada -> {
            BloqueioQuadra bloqueio = chamada.getArgument(0);
            bloqueiosGravados.add(bloqueio.getQuadra().getId());
            return bloqueio;
        });
    }

    @Test
    void confirmaSemTaxaENotificaSemCobranca() {
        var cobrancas = mock(PagamentoRepository.class);
        var pagamentos = new PagamentoService(cobrancas, null, null, reservas, statusReserva,
                mock(LogReservaRepository.class), null);
        org.springframework.test.util.ReflectionTestUtils.setField(pagamentos, "cancelamentos", cancelamentos);
        org.springframework.test.util.ReflectionTestUtils.setField(reservar, "conciliacaoPagamentos", pagamentos);
        var confirmada = new ReservaStatus();
        confirmada.setDescricao("Confirmada");
        when(statusReserva.findByDescricaoIgnoreCase("Confirmada")).thenReturn(Optional.of(confirmada));
        var pedido = reserva(1L);
        doAnswer(chamada -> {
            Reserva criada = chamada.getArgument(0);
            criada.setId(42L);
            return criada;
        }).when(reservas).save(any(Reserva.class));
        when(reservas.buscarPorIdComBloqueio(42L)).thenReturn(Optional.of(pedido));
        var criada = reservar.criar(pedido, cliente, BigDecimal.ZERO);
        assertSame(confirmada, criada.getStatus());
        assertNull(criada.getDataExpiracao());
        verify(cancelamentos).notificarConfirmacao(criada, true);
        verify(cobrancas, never()).save(any());
    }

    @Test
    void taxaPositivaExigePagamentoMesmoComOrcamentoAdulterado() {
        arenas.findById(1L).orElseThrow().setPercentualTaxaReserva(BigDecimal.TEN);
        assertThrows(ConflitoAgendaException.class, () -> reservar.criar(reserva(1L), cliente, BigDecimal.ZERO));
        var criada = reservar.criar(reserva(2L), cliente, BigDecimal.TEN);
        assertEquals("Pendente", criada.getStatus().getDescricao());
        assertNotNull(criada.getDataExpiracao());
        verify(cancelamentos, never()).notificarConfirmacao(any(), anyBoolean());
    }

    @Test
    void editaQuadraSemMudarArenaOuReservas() {
        var dados = new Quadra();
        dados.setDescricao("Campo 1 - coberto");
        dados.setModalidade("Futebol");
        dados.setPercentualTaxaReserva(BigDecimal.TEN);
        var atualizada = interditar.atualizar(1L, dados, administrador);
        assertEquals("Campo 1 - coberto", atualizada.getDescricao());
        assertEquals("Futebol", atualizada.getModalidade());
        assertEquals(BigDecimal.TEN, atualizada.getPercentualTaxaReserva());
        assertEquals(1L, atualizada.getArena().getId());
        assertNull(interditar.atualizar(1L, new Quadra(), administrador, null, null, true).getPercentualTaxaReserva());
        verifyNoInteractions(cancelamentos);
    }

    @Test
    void edicaoArenaRestritaAoDonoPreservaVinculos() {
        var service = new ArenaService(mock(LogArenaRepository.class), arenas, null);
        var arena = arenas.findById(1L).orElseThrow();
        var status = arena.getStatus();
        var dados = new com.locasport.LocaSport.dto.EdicaoArena("Nova", "Rua A", "999999999", "Coberta",
                BigDecimal.ONE, BigDecimal.TEN, BigDecimal.TEN);
        var outro = new Usuario();
        outro.setId(9L);
        outro.setPerfil("Administrador");
        assertEquals(403, assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> service.atualizar(1L, dados, outro)).getStatusCode().value());
        verify(arenas, never()).save(any());
        service.atualizar(1L, dados, administrador);
        verify(arenas).save(arena);
        assertSame(administrador, arena.getAdministrador());
        assertSame(status, arena.getStatus());
        assertEquals("Nova", arena.getNome());
        assertEquals(BigDecimal.TEN, arena.getPercentualTaxaReserva());
    }

    @Test
    void suspensaoGlobalBloqueiaReservaSemInterditar() {
        var inativa = new QuadraStatus();
        inativa.setDescricao("Inativa");
        when(statusQuadra.findAll()).thenReturn(List.of(inativa));
        var global = new Usuario();
        global.setPerfil("SuperAdmin");
        global.setId(99L);
        interditar.desativar(1L, global);
        assertThrows(ConflitoAgendaException.class, () -> reservar.salvar(reserva(1L), cliente));
        verifyNoInteractions(cancelamentos);
    }

    @Test
    void duasReservasDaMesmaQuadraRevalidamAposEsperar() throws Exception {
        concorrer(() -> reservar.salvar(reserva(1L), cliente), () -> reservar.salvar(reserva(1L), cliente),
                "já possui uma reserva");
        verify(reservas).save(any(Reserva.class));
    }

    @Test
    void falhaNaAuditoriaAposCancelamentosSolicitaRollback() {
        var transacoes = mock(org.springframework.transaction.PlatformTransactionManager.class);
        var tx = mock(org.springframework.transaction.TransactionStatus.class);
        when(transacoes.getTransaction(any())).thenReturn(tx);
        var interceptor = new org.springframework.transaction.interceptor.TransactionInterceptor();
        interceptor.setTransactionManager(transacoes);
        interceptor.setTransactionAttributeSource(
                new org.springframework.transaction.annotation.AnnotationTransactionAttributeSource());
        var factory = new org.springframework.aop.framework.ProxyFactory(bloquear);
        factory.addAdvice(interceptor);
        var servico = (BloqueioQuadraService) factory.getProxy();
        var primeira = reserva(1L);
        var segunda = reserva(1L);
        primeira.setId(7L);
        segunda.setId(8L);
        var status = new ReservaStatus();
        status.setDescricao("Pendente");
        primeira.setStatus(status);
        segunda.setStatus(status);
        var afetadas = List.of(primeira, segunda);
        when(reservas.afetadasComBloqueio(1L, data, INICIO, FIM)).thenReturn(afetadas);
        when(logsQuadra.save(any())).thenThrow(new IllegalStateException("Falha simulada"));
        var previa = afetadas.stream().map(BloqueioQuadraService.Afetada::de).toList();
        assertThrows(IllegalStateException.class, () -> servico.salvar(bloqueio(1L), administrador, previa));
        verify(cancelamentos).cancelarPorInterdicao(afetadas, administrador, "Manutenção");
        verify(transacoes).rollback(tx);
        verify(transacoes, never()).commit(any());
    }

    @Test
    void bloqueioConcorrenteRevalidaReservaAposEsperar() throws Exception {
        concorrer(() -> reservar.salvar(reserva(1L), cliente), () -> bloquear.salvar(bloqueio(1L), administrador, null),
                "Confira as reservas afetadas");
        verify(bloqueios, never()).save(any());
    }

    @Test
    void reservaConcorrenteRevalidaInterdicaoAposEsperar() throws Exception {
        var dados = new Quadra();
        dados.setStatus(interditada);
        concorrer(() -> interditar.atualizar(1L, dados, administrador, "Manutenção", 0),
                () -> reservar.salvar(reserva(1L), cliente), "está interditada");
        verify(cancelamentos).interditar(1L, administrador, "Manutenção", 0);
        verify(reservas, never()).save(any(Reserva.class));
    }

    @Test
    void reservaDeOutraQuadraTerminaAntesDeLiberarAPrimeira() throws Exception {
        concorrer(() -> reservar.salvar(reserva(1L), cliente), () -> reservar.salvar(reserva(2L), cliente), null);
        assertEquals(Set.of(1L, 2L), reservasGravadas);
    }

    @Test
    void deslocarDisponibilidadeBloqueiaQuadrasPorIdAntesDeRelerRegistro() {
        var existente = new Disponibilidade();
        existente.setId(7L);
        existente.setQuadra(quadra(2L, null));
        var novosDados = new Disponibilidade();
        novosDados.setQuadra(quadra(1L, null));
        when(horarios.buscarQuadraId(7L)).thenReturn(Optional.of(2L));
        when(horarios.findById(7L)).thenReturn(Optional.of(existente));
        when(horarios.save(existente)).thenReturn(existente);

        naTransacao(() -> disponibilidade.atualizar(7L, novosDados, administrador), true);

        var ordem = inOrder(quadras, horarios);
        ordem.verify(horarios).buscarQuadraId(7L);
        ordem.verify(quadras).buscarPorIdComBloqueio(1L);
        ordem.verify(quadras).buscarPorIdComBloqueio(2L);
        ordem.verify(horarios).findById(7L);
        ordem.verify(horarios).save(existente);
        assertEquals(1L, existente.getQuadra().getId());
    }

    private void concorrer(Runnable primeira, Runnable segunda, String conflito) throws Exception {
        try (var executor = Executors.newFixedThreadPool(2)) {
            var inicial = executor.submit(() -> naTransacao(primeira, false));
            try {
                if (!primeiraAntesDoCommit.await(5, TimeUnit.SECONDS)) {
                    inicial.get(1, TimeUnit.SECONDS);
                    fail("A primeira transação não chegou à barreira.");
                }
                var concorrente = executor.submit(() -> naTransacao(segunda, true));
                assertTrue(segundaPediuLock.await(5, TimeUnit.SECONDS));
                if (conflito == null) {
                    concorrente.get(5, TimeUnit.SECONDS);
                } else {
                    assertThrows(TimeoutException.class, () -> concorrente.get(150, TimeUnit.MILLISECONDS));
                    liberarPrimeira.countDown();
                    var erro = assertThrows(ExecutionException.class, () -> concorrente.get(5, TimeUnit.SECONDS));
                    assertInstanceOf(IllegalArgumentException.class, erro.getCause());
                    assertTrue(erro.getCause().getMessage().contains(conflito));
                }
            } finally {
                liberarPrimeira.countDown();
            }
            inicial.get(5, TimeUnit.SECONDS);
        }
    }

    private void naTransacao(Runnable acao, boolean segunda) {
        segundaThread.set(segunda);
        try {
            acao.run();
            if (!segunda) {
                primeiraAntesDoCommit.countDown();
                assertTrue(liberarPrimeira.await(5, TimeUnit.SECONDS));
            }
        } catch (InterruptedException erro) {
            Thread.currentThread().interrupt();
            throw new AssertionError(erro);
        } finally {
            locks.values().stream().filter(ReentrantLock::isHeldByCurrentThread).forEach(ReentrantLock::unlock);
            segundaThread.remove();
        }
    }

    private Reserva reserva(long quadraId) {
        var reserva = new Reserva();
        reserva.setQuadra(quadra(quadraId, null));
        reserva.setData(data);
        reserva.setHora_Inicio(INICIO);
        reserva.setHora_Fim(FIM);
        return reserva;
    }

    private BloqueioQuadra bloqueio(long quadraId) {
        var bloqueio = new BloqueioQuadra();
        bloqueio.setQuadra(quadra(quadraId, null));
        bloqueio.setData(data);
        bloqueio.setHoraInicio(INICIO);
        bloqueio.setHoraFim(FIM);
        bloqueio.setMotivo("Manutenção");
        return bloqueio;
    }

    private static Quadra quadra(long id, Arena arena) {
        var quadra = new Quadra();
        quadra.setId(id);
        quadra.setArena(arena);
        return quadra;
    }
}
