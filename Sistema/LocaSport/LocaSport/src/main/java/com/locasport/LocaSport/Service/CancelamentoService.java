package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.config.HorarioLocaSport;
import com.locasport.LocaSport.model.*;
import com.locasport.LocaSport.repository.*;
import java.math.BigDecimal;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CancelamentoService {
    static final String RECEBIMENTO_SEM_CONFIRMACAO = "RecebimentoSemConfirmacaoDaReserva";
    static final String PAGAMENTO_EXCEDENTE = "PagamentoExcedenteMercadoPago";
    static final String QUITACAO_EM_REVISAO = "PagamentoEmRevisaoDeQuitacao";
    private final ReservaRepository reservas;
    private final ReservaStatusRepository status;
    private final PagamentoRepository pagamentos;
    private final LogReservaRepository logs;
    private final LogPagamentoRepository logsPagamento;
    private final JdbcTemplate banco;
    private final Clock relogio;

    public CancelamentoService(ReservaRepository reservas, ReservaStatusRepository status,
            PagamentoRepository pagamentos, LogReservaRepository logs, LogPagamentoRepository logsPagamento,
            JdbcTemplate banco, Clock relogio) {
        this.reservas = reservas;
        this.status = status;
        this.pagamentos = pagamentos;
        this.logs = logs;
        this.logsPagamento = logsPagamento;
        this.banco = banco;
        this.relogio = relogio;
    }

    public record Previa(boolean permitido, boolean direitoEstorno, BigDecimal valorPago, List<Long> pagamentos) {}
    public record Confirmacao(@jakarta.validation.constraints.NotBlank String motivo, Previa previa) {}
    enum DecisaoEstorno { ESTORNAR, RETER, REVISAR, INAPLICAVEL }
    enum Quitacao { SEM_OUTRA, OUTRA_ORDER, INDETERMINADA }
    private record Cancelamento(LocalDateTime instante, String origem, Boolean direito, BigDecimal retido) {}

    @Transactional(readOnly = true)
    public Previa previa(Long id, Usuario usuario) {
        return previa(propria(reservas.findById(id).orElse(null), usuario), relogio.instant());
    }

    private Previa previa(Reserva reserva, Instant agora) {
        if (!cancelavel(reserva) || reserva.getData() == null || reserva.getHora_Inicio() == null) {
            return new Previa(false, false, BigDecimal.ZERO, List.of());
        }
        Instant inicio = reserva.getData().atTime(reserva.getHora_Inicio())
                .atZone(HorarioLocaSport.FUSO_ARENAS).toInstant();
        boolean permitido = inicio.isAfter(agora);
        var pagas = pagamentos.findByReserva_IdOrderByIdDesc(reserva.getId()).stream()
                .filter(CancelamentoService::aprovado).filter(p -> !foraDaPoliticaDeCancelamento(p) && !recebimentoSemConfirmacao(p)).toList();
        return new Previa(permitido, permitido && !inicio.isBefore(agora.plus(Duration.ofHours(24))),
                pagas.stream().map(Pagamento::getValorTaxa).filter(java.util.Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add),
                pagas.stream().map(Pagamento::getId).toList());
    }

    @Transactional
    public void cancelar(Long id, Usuario usuario, Confirmacao confirmacao) {
        Reserva reserva = propria(reservas.buscarPorIdComBloqueio(id).orElse(null), usuario);
        Instant agora = relogio.instant();
        Previa atual = previa(reserva, agora);
        Previa aceita = confirmacao == null ? null : confirmacao.previa();
        if (!atual.permitido() || aceita == null || aceita.valorPago() == null
                || aceita.valorPago().compareTo(atual.valorPago()) != 0
                || !atual.pagamentos().equals(aceita.pagamentos())
                || aceita.direitoEstorno() != atual.direitoEstorno() || !aceita.permitido()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "As condições mudaram. Consulte a reserva e confirme novamente.");
        }
        registrar(reserva, usuario, validarMotivo(confirmacao.motivo()), "CLIENTE", atual.direitoEstorno(), agora);
    }

    @Transactional
    public Reserva cancelar(Long id, Usuario usuario) {
        Reserva reserva = propria(reservas.buscarPorIdComBloqueio(id).orElse(null), usuario);
        Instant agora = relogio.instant();
        Previa atual = previa(reserva, agora);
        if (!atual.permitido()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A reserva não pode ser cancelada.");
        }
        registrar(reserva, usuario, "Cancelamento a pedido do cliente.", "CLIENTE", atual.direitoEstorno(), agora);
        return reserva;
    }

    public List<Reserva> futuras(Long quadraId, boolean bloquear) {
        LocalDateTime agora = HorarioLocaSport.emHorarioLocal(relogio.instant());
        return bloquear ? reservas.futurasComBloqueio(quadraId, agora.toLocalDate(), agora.toLocalTime())
                : reservas.futuras(quadraId, agora.toLocalDate(), agora.toLocalTime());
    }

    @Transactional
    public void interditar(Long quadraId, Usuario usuario, String motivo, Integer quantidade) {
        String texto = validarMotivo(motivo);
        var afetadas = futuras(quadraId, true);
        if (quantidade == null || quantidade != afetadas.size()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A quantidade de reservas mudou. Consulte o impacto novamente.");
        }
        cancelarPorInterdicao(afetadas, usuario, texto);
    }

    public record Pendencias(int estornosSolicitados, int cobrancasEmCancelamento, int revisoes) {
        Pendencias somar(Pendencias outra) {
            return new Pendencias(estornosSolicitados + outra.estornosSolicitados,
                    cobrancasEmCancelamento + outra.cobrancasEmCancelamento, revisoes + outra.revisoes);
        }
    }

    // A transação chamadora já bloqueou a quadra e as reservas e conferiu a prévia.
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public Pendencias cancelarPorInterdicao(List<Reserva> afetadas, Usuario usuario, String texto) {
        Instant agora = relogio.instant();
        var total = new Pendencias(0, 0, 0);
        for (Reserva reserva : afetadas) {
            total = total.somar(registrar(reserva, usuario, texto, "ADMINISTRADOR", true, agora));
        }
        return total;
    }

    private Pendencias registrar(Reserva reserva, Usuario usuario, String motivo, String origem, boolean direito, Instant instante) {
        var agora = HorarioLocaSport.emUtc(instante);
        int estornos = 0, cobrancas = 0, revisoes = 0;
        String anterior = RegistroLog.status(reserva);
        reserva.setStatus(status.findByDescricaoIgnoreCase("Cancelada").orElseThrow());
        banco.update("""
                INSERT INTO reserva_cancelamento(reserva_id, responsavel_id, data_hora, motivo, origem, direito_estorno)
                VALUES (?,?,?,?,?,?)
                """, reserva.getId(), usuario.getId(), agora, motivo, origem, direito);

        LogReserva log = new LogReserva();
        log.setAcao("CLIENTE".equals(origem) ? "CancelamentoCliente" : "CancelamentoInterdicao");
        log.setData_hora(agora);
        log.setUsuario(usuario);
        log.setReserva(reserva);
        BigDecimal valorSolicitado = BigDecimal.ZERO;
        BigDecimal valorRetido = BigDecimal.ZERO;

        String contexto = "Sua reserva na " + reserva.getQuadra().getDescricao() + ", agendada para "
                + reserva.getData().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) + ", das "
                + reserva.getHora_Inicio().format(DateTimeFormatter.ofPattern("HH:mm")) + " às "
                + reserva.getHora_Fim().format(DateTimeFormatter.ofPattern("HH:mm")) + ", foi cancelada"
                + ("ADMINISTRADOR".equals(origem) ? " devido à interdição da quadra." : " a seu pedido.");
        notificar(reserva, 0L, log.getAcao(), "Reserva cancelada", contexto + "\nMotivo: " + motivo);
        if ("Confirmada".equalsIgnoreCase(anterior)) {
            notificarAdministrador(reserva, "CLIENTE".equals(origem) ? "CancelamentoCliente" : "CancelamentoInterdicao",
                    0L, "Reserva cancelada", "CLIENTE".equals(origem)
                            ? "Cancelamento a pedido do cliente." : "Cancelamento por interdição da quadra.");
        }
        var cancelamento = new Cancelamento(agora, origem, direito, BigDecimal.ZERO);
        for (Pagamento pagamento : pagamentos.findByReserva_IdOrderByIdDesc(reserva.getId())) {
            if (foraDaPoliticaDeCancelamento(pagamento) || recebimentoSemConfirmacao(pagamento)) continue;
            var decisao = decidir(pagamento, cancelamento, null, true);
            if (decisao == DecisaoEstorno.ESTORNAR) {
                boolean solicitou = enfileirarEstorno(pagamento, RegistroLog.SISTEMA,
                        "CLIENTE".equals(origem) ? "PEDIDO_CLIENTE" : "INTERDICAO");
                if (solicitou) {
                    estornos++;
                    valorSolicitado = valorSolicitado.add(pagamento.getValorTaxa());
                }
            } else if (decisao == DecisaoEstorno.RETER) {
                valorRetido = valorRetido.add(reterTaxa(pagamento, usuario));
            } else if (decisao == DecisaoEstorno.REVISAR) {
                registrarRevisao(pagamento, RegistroLog.SISTEMA);
                revisoes++;
            } else if (pagamento.getMercadoPagoOrderId() != null && pagamento.getDataEstorno() == null
                    && !pagamento.isAprovacaoSimulada() && !aprovado(pagamento)
                    && pagamento.getValorTaxa() != null && pagamento.getValorTaxa().signum() > 0) {
                if (enfileirar(pagamento, "CANCELAR", RegistroLog.SISTEMA,
                        "CLIENTE".equals(origem) ? "PEDIDO_CLIENTE" : "INTERDICAO")) {
                    cobrancas++;
                }
            }
        }
        var detalhes = RegistroLog.reserva(reserva);
        detalhes.putAll(RegistroLog.dados("direitoEstorno", direito, "valorSolicitadoEstorno", valorSolicitado,
                "valorRetido", valorRetido, "motivo", "CLIENTE".equals(origem) ? "PEDIDO_CLIENTE" : "INTERDICAO",
                "referenciaMotivo", "reserva_cancelamento"));
        RegistroLog.preencher(log, RegistroLog.autor(usuario),
                "CLIENTE".equals(origem) ? "Reserva cancelada a pedido do cliente." : "Reserva cancelada por interdição da quadra.",
                anterior, RegistroLog.status(reserva), "Sucesso", detalhes);
        logs.save(log);
        return new Pendencias(estornos, cobrancas, revisoes);
    }

    public void solicitarCancelamentoCobranca(Pagamento pagamento) {
        if (pagamento.getMercadoPagoOrderId() != null) {
            enfileirar(pagamento, "CANCELAR", RegistroLog.SISTEMA, "EXPIRACAO");
        }
    }

    void tratarAprovacaoTardia(Pagamento pagamento, LocalDateTime aprovadaEm, BigDecimal valorPago, String origem) {
        var decisao = valorPago != null && valorPago.compareTo(pagamento.getValorTaxa()) == 0
                ? decidirEstorno(pagamento, aprovadaEm, false, false) : DecisaoEstorno.REVISAR;
        switch (decisao) {
            case ESTORNAR -> enfileirarEstorno(pagamento, origem, "APROVACAO_TARDIA");
            case RETER -> reterTaxa(pagamento, null);
            case REVISAR -> registrarRevisao(pagamento, origem);
            case INAPLICAVEL -> { }
        }
    }

    DecisaoEstorno decidirEstorno(Pagamento pagamento, LocalDateTime aprovadaEm, boolean usarRegistroLocal,
            boolean moedaComprovada) {
        if (foraDaPoliticaDeCancelamento(pagamento)) {
            return moedaComprovada && aprovado(pagamento) && classificarQuitacao(pagamento) == Quitacao.OUTRA_ORDER
                    && logsPagamento.existsByPagamento_IdAndAcaoIn(pagamento.getId(), List.of(PAGAMENTO_EXCEDENTE))
                    ? DecisaoEstorno.ESTORNAR : DecisaoEstorno.REVISAR;
        }
        if (recebimentoSemConfirmacao(pagamento)) {
            return decidirExpiracao(pagamento, aprovadaEm, false);
        }
        Reserva reserva = pagamento.getReserva();
        if ("Cancelada".equalsIgnoreCase(RegistroLog.status(reserva))) {
            var registros = banco.query("""
                    SELECT data_hora, origem, direito_estorno, valor_retido
                    FROM reserva_cancelamento WHERE reserva_id = ? FOR UPDATE
                    """, (rs, i) -> new Cancelamento(rs.getObject("data_hora", LocalDateTime.class),
                    rs.getString("origem"), rs.getObject("direito_estorno", Boolean.class),
                    rs.getBigDecimal("valor_retido")), reserva.getId());
            if (registros.size() == 1) {
                var registro = registros.getFirst();
                boolean jaReconhecido = usarRegistroLocal && aprovadaEm == null && registro.instante() != null
                        && pagamento.getDataConfirmacao() != null
                        && pagamento.getDataConfirmacao().isBefore(registro.instante());
                return decidir(pagamento, registro, aprovadaEm, jaReconhecido);
            }
            if (registros.isEmpty() && logs.existsByReserva_IdAndAcao(reserva.getId(), "ExpiracaoAutomatica")
                    && reserva.getDataExpiracao() != null) {
                return decidirExpiracao(pagamento, aprovadaEm, true);
            }
            return DecisaoEstorno.REVISAR;
        }
        if ("Pendente".equalsIgnoreCase(RegistroLog.status(reserva))
                || "Expirada".equalsIgnoreCase(RegistroLog.status(reserva))) {
            return decidirExpiracao(pagamento, aprovadaEm, "Expirada".equalsIgnoreCase(RegistroLog.status(reserva)));
        }
        return DecisaoEstorno.REVISAR;
    }

    private boolean recebimentoSemConfirmacao(Pagamento pagamento) {
        return logsPagamento.existsByPagamento_IdAndAcaoIn(pagamento.getId(), List.of(RECEBIMENTO_SEM_CONFIRMACAO));
    }

    private DecisaoEstorno decidirExpiracao(Pagamento pagamento, LocalDateTime aprovadaEm, boolean horarioLiberado) {
        LocalDateTime prazo = PagamentoService.prazoEfetivo(pagamento);
        if (prazo == null || aprovadaEm == null || aprovadaEm.equals(prazo)) return DecisaoEstorno.REVISAR;
        if (horarioLiberado && aprovadaEm.isBefore(prazo)) {
            return aprovado(pagamento) && pagamento.getValorTaxa() != null && pagamento.getValorTaxa().signum() > 0
                    ? DecisaoEstorno.ESTORNAR : DecisaoEstorno.REVISAR;
        }
        return decidir(pagamento, new Cancelamento(prazo, "EXPIRACAO", true, BigDecimal.ZERO), aprovadaEm, false);
    }

    Quitacao classificarQuitacao(Pagamento pagamento) {
        Long reservaId = pagamento.getReserva().getId();
        var quitacoes = pagamentos.buscarQuitacoesComBloqueio(reservaId).stream().distinct().toList();
        if (quitacoes.size() == 1 && !quitacoes.getFirst().equals(pagamento.getId())) {
            Pagamento titular = pagamentos.bloquearPorId(quitacoes.getFirst()).orElse(null);
            if (titular != null && !titular.isAprovacaoSimulada()
                    && (aprovado(titular) || titular.getDataEstorno() != null)
                    && titular.getMercadoPagoOrderId() != null
                    && !titular.getMercadoPagoOrderId().equals(pagamento.getMercadoPagoOrderId())
                    && titular.getMercadoPagoPaymentId() != null
                    && !titular.getMercadoPagoPaymentId().equals(pagamento.getMercadoPagoPaymentId())
                    && titular.getValorTaxa() != null && titular.getValorTaxa().compareTo(pagamento.getValorTaxa()) == 0) {
                return Quitacao.OUTRA_ORDER;
            }
        }
        if (!quitacoes.isEmpty() || "Confirmada".equalsIgnoreCase(RegistroLog.status(pagamento.getReserva()))
                || !pagamentos.buscarOutrosRecebimentosComBloqueio(reservaId, pagamento.getId()).isEmpty()) {
            return Quitacao.INDETERMINADA;
        }
        return Quitacao.SEM_OUTRA;
    }

    void enfileirarEstornoExcedente(Pagamento pagamento, String origem) {
        enfileirarEstorno(pagamento, origem, "PAGAMENTO_EXCEDENTE");
    }

    private boolean foraDaPoliticaDeCancelamento(Pagamento pagamento) {
        return pagamento.getId() != null && logsPagamento.existsByPagamento_IdAndAcaoIn(
                pagamento.getId(), List.of(PAGAMENTO_EXCEDENTE, QUITACAO_EM_REVISAO));
    }

    private DecisaoEstorno decidir(Pagamento pagamento, Cancelamento cancelamento,
            LocalDateTime aprovadaEm, boolean jaReconhecido) {
        if (!aprovado(pagamento) || pagamento.getValorTaxa() == null || pagamento.getValorTaxa().signum() <= 0) {
            return DecisaoEstorno.INAPLICAVEL;
        }
        if (pagamento.getMercadoPagoOrderId() == null || pagamento.getMercadoPagoOrderId().isBlank()
                || cancelamento.instante() == null
                || (cancelamento.retido() != null && cancelamento.retido().signum() < 0)) {
            return DecisaoEstorno.REVISAR;
        }
        if ("EXPIRACAO".equals(cancelamento.origem())) {
            return aprovadaEm != null && aprovadaEm.isAfter(cancelamento.instante())
                    ? DecisaoEstorno.ESTORNAR : DecisaoEstorno.REVISAR;
        }
        boolean cliente = "CLIENTE".equals(cancelamento.origem());
        boolean administrador = "ADMINISTRADOR".equals(cancelamento.origem());
        if ((!cliente && !administrador) || cancelamento.direito() == null
                || (administrador && !cancelamento.direito())
                || (cancelamento.direito() && cancelamento.retido() != null && cancelamento.retido().signum() > 0)) {
            return DecisaoEstorno.REVISAR;
        }
        if (!jaReconhecido) {
            if (aprovadaEm == null || aprovadaEm.equals(cancelamento.instante())) return DecisaoEstorno.REVISAR;
            if (aprovadaEm.isAfter(cancelamento.instante())) return DecisaoEstorno.ESTORNAR;
        }
        return cancelamento.direito() ? DecisaoEstorno.ESTORNAR : DecisaoEstorno.RETER;
    }

    private BigDecimal reterTaxa(Pagamento pagamento, Usuario usuario) {
        BigDecimal taxa = pagamento.getValorTaxa();
        banco.update("UPDATE reserva_cancelamento SET valor_retido = COALESCE(valor_retido, 0) + ? WHERE reserva_id = ?",
                taxa, pagamento.getReserva().getId());
        logPagamento(pagamento, usuario, "TaxaRetidaCancelamentoCliente", RegistroLog.SISTEMA, "PEDIDO_CLIENTE");
        return taxa;
    }

    private void registrarRevisao(Pagamento pagamento, String origem) {
        logPagamento(pagamento, null, "EstornoEmRevisao", origem, "ELEGIBILIDADE_INDETERMINADA");
    }

    private boolean enfileirarEstorno(Pagamento pagamento, String origem, String motivo) {
        boolean inseriu = enfileirar(pagamento, "ESTORNAR", origem, motivo);
        if (inseriu) notificarEstorno(pagamento, "EstornoSolicitado", "Estorno solicitado",
                "Registramos a solicitação de devolução da taxa da reserva #" + pagamento.getReserva().getId()
                + ". A confirmação depende do Mercado Pago.");
        return inseriu;
    }

    private boolean enfileirar(Pagamento pagamento, String operacao, String origem, String motivo) {
        if (Boolean.TRUE.equals(banco.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM pagamento_operacao WHERE pagamento_id = ? AND operacao = ?)
                """, Boolean.class, pagamento.getId(), operacao))) return false;
        int inseriu = banco.update("""
                INSERT INTO pagamento_operacao(pagamento_id, operacao, proxima_tentativa)
                VALUES (?, ?, UTC_TIMESTAMP())
                ON DUPLICATE KEY UPDATE id = id
                """, pagamento.getId(), operacao);
        if (inseriu == 1) {
            logPagamento(pagamento, null, "ESTORNAR".equals(operacao) ? "EstornoSolicitado" : "CancelamentoCobrancaSolicitado",
                    origem, motivo);
        }
        return inseriu == 1;
    }

    private void logPagamento(Pagamento pagamento, Usuario usuario, String acao, String origem, String motivo) {
        LogPagamento log = new LogPagamento();
        log.setPagamento(pagamento);
        log.setUsuario(usuario);
        log.setAcao(acao);
        log.setData_hora(HorarioLocaSport.emUtc(relogio.instant()));
        var detalhes = RegistroLog.pagamento(pagamento);
        detalhes.put("motivo", motivo);
        String descricao = switch (acao) {
            case "EstornoSolicitado" -> "Estorno da taxa solicitado.";
            case "CancelamentoCobrancaSolicitado" -> "Cancelamento da cobrança solicitado.";
            case "EstornoEmRevisao" -> "O pagamento requer revisão da elegibilidade ao estorno.";
            default -> "Taxa retida no cancelamento a pedido do cliente.";
        };
        if ("EstornoSolicitado".equals(acao)) detalhes.put("valorSolicitadoEstorno", pagamento.getValorTaxa());
        if ("TaxaRetidaCancelamentoCliente".equals(acao)) detalhes.put("valorRetido", pagamento.getValorTaxa());
        RegistroLog.preencher(log, usuario == null ? RegistroLog.sistema(origem) : RegistroLog.autor(usuario),
                descricao, RegistroLog.status(pagamento), RegistroLog.status(pagamento),
                "EstornoEmRevisao".equals(acao) ? "Pendente" : acao.endsWith("Solicitado") ? "Solicitado" : "Sucesso", detalhes);
        logsPagamento.save(log);
    }

    public void notificarEstorno(Pagamento pagamento, String tipo, String titulo, String mensagem) {
        notificar(pagamento.getReserva(), pagamento.getId(), tipo, titulo, mensagem);
        if ("EstornoConfirmado".equals(tipo)) {
            notificarAdministrador(pagamento.getReserva(), tipo, pagamento.getId(), titulo,
                    "O Mercado Pago confirmou o estorno da taxa de reserva.");
        }
    }

    public void notificarConfirmacao(Reserva reserva, boolean semTaxa) {
        notificarAdministrador(reserva, "Confirmacao", 0L, "Reserva confirmada",
                semTaxa ? "Confirmação sem taxa de reserva." : "Reserva confirmada.");
    }

    private void notificarAdministrador(Reserva reserva, String tipo, long evento, String titulo, String descricao) {
        String mensagem = descricao + " " + (reserva.getUsuario() == null ? "Cliente não identificado"
                : reserva.getUsuario().getNome()) + " · " + reserva.getQuadra().getDescricao() + " · "
                + reserva.getQuadra().getArena().getNome() + " · "
                + reserva.getData().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) + ", das "
                + reserva.getHora_Inicio().format(DateTimeFormatter.ofPattern("HH:mm")) + " às "
                + reserva.getHora_Fim().format(DateTimeFormatter.ofPattern("HH:mm")) + ".";
        banco.update("""
                INSERT INTO notificacao_cliente(usuario_id,reserva_id,chave_evento,tipo,titulo,mensagem,data_criacao,lida)
                SELECT a.administrador_id,r.id,?,?,?,?,UTC_TIMESTAMP(),FALSE
                FROM reserva r JOIN quadra q ON q.id=r.quadra_id JOIN arena a ON a.id=q.arena_id
                JOIN usuario admin ON admin.id=a.administrador_id
                WHERE r.id=? AND LOWER(admin.perfil)='administrador'
                ON DUPLICATE KEY UPDATE lida = notificacao_cliente.lida
                """, evento, "ADMIN_" + tipo, titulo, mensagem, reserva.getId());
    }

    private void notificar(Reserva reserva, Long evento, String tipo, String titulo, String mensagem) {
        if (reserva.getUsuario() == null) return;
        banco.update("""
                INSERT INTO notificacao_cliente(usuario_id,reserva_id,chave_evento,tipo,titulo,mensagem,data_criacao,lida)
                VALUES (?,?,?,?,?,?,UTC_TIMESTAMP(),FALSE)
                ON DUPLICATE KEY UPDATE id = id
                """, reserva.getUsuario().getId(), reserva.getId(), evento, tipo, titulo, mensagem);
    }

    public static String validarMotivo(String motivo) {
        if (motivo == null || motivo.isBlank() || motivo.strip().length() > 500) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe um motivo de até 500 caracteres.");
        }
        return motivo.strip();
    }

    public static Reserva propria(Reserva reserva, Usuario usuario) {
        if (!"Cliente".equalsIgnoreCase(usuario.getPerfil())) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        if (reserva == null || reserva.getUsuario() == null || !reserva.getUsuario().getId().equals(usuario.getId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Reserva não encontrada.");
        }
        return reserva;
    }

    private static boolean aprovado(Pagamento pagamento) {
        return pagamento.getDataEstorno() == null && !pagamento.isAprovacaoSimulada()
                && pagamento.getStatus() != null && "Aprovado".equalsIgnoreCase(pagamento.getStatus().getDescricao());
    }

    private static boolean cancelavel(Reserva reserva) {
        return reserva.getStatus() != null && ("Pendente".equalsIgnoreCase(reserva.getStatus().getDescricao())
                || "Confirmada".equalsIgnoreCase(reserva.getStatus().getDescricao()));
    }
}

