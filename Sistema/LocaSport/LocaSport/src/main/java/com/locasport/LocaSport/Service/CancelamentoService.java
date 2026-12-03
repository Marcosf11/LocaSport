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
    public record Confirmacao(String motivo, Previa previa) {}

    @Transactional(readOnly = true)
    public Previa previa(Long id, Usuario usuario) {
        return previa(propria(reservas.findById(id).orElse(null), usuario));
    }

    private Previa previa(Reserva reserva) {
        if (!cancelavel(reserva) || reserva.getData() == null || reserva.getHora_Inicio() == null) {
            return new Previa(false, false, BigDecimal.ZERO, List.of());
        }
        Instant agora = relogio.instant();
        Instant inicio = reserva.getData().atTime(reserva.getHora_Inicio())
                .atZone(HorarioLocaSport.FUSO_ARENAS).toInstant();
        boolean permitido = inicio.isAfter(agora);
        var pagas = pagamentos.findByReserva_IdOrderByIdDesc(reserva.getId()).stream()
                .filter(CancelamentoService::aprovado).toList();
        return new Previa(permitido, permitido && !inicio.isBefore(agora.plus(Duration.ofHours(24))),
                pagas.stream().map(Pagamento::getValorTaxa).filter(java.util.Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add),
                pagas.stream().map(Pagamento::getId).toList());
    }

    @Transactional
    public void cancelar(Long id, Usuario usuario, Confirmacao confirmacao) {
        Reserva reserva = propria(reservas.buscarPorIdComBloqueio(id).orElse(null), usuario);
        Previa atual = previa(reserva);
        Previa aceita = confirmacao == null ? null : confirmacao.previa();
        if (!atual.permitido() || aceita == null || aceita.valorPago() == null
                || aceita.valorPago().compareTo(atual.valorPago()) != 0
                || !atual.pagamentos().equals(aceita.pagamentos())
                || aceita.direitoEstorno() != atual.direitoEstorno() || !aceita.permitido()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "As condições mudaram. Consulte a reserva e confirme novamente.");
        }
        registrar(reserva, usuario, validarMotivo(confirmacao.motivo()), "CLIENTE", atual.direitoEstorno());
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
        afetadas.forEach(reserva -> registrar(reserva, usuario, texto, "ADMINISTRADOR", true));
    }

    private void registrar(Reserva reserva, Usuario usuario, String motivo, String origem, boolean direito) {
        var agora = HorarioLocaSport.emUtc(relogio.instant());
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
        for (Pagamento pagamento : pagamentos.findByReserva_IdOrderByIdDesc(reserva.getId())) {
            if (aprovado(pagamento) && direito) {
                boolean solicitou = solicitarEstorno(pagamento, RegistroLog.SISTEMA,
                        "CLIENTE".equals(origem) ? "PEDIDO_CLIENTE" : "INTERDICAO");
                if (solicitou) valorSolicitado = valorSolicitado.add(pagamento.getValorTaxa());
            } else if (aprovado(pagamento)) {
                banco.update("UPDATE reserva_cancelamento SET valor_retido = valor_retido + ? WHERE reserva_id = ?",
                        pagamento.getValorTaxa(), reserva.getId());
                valorRetido = valorRetido.add(pagamento.getValorTaxa());
                logPagamento(pagamento, usuario, "TaxaRetidaCancelamentoCliente",
                        RegistroLog.SISTEMA, "PEDIDO_CLIENTE");
            } else if (pagamento.getMercadoPagoOrderId() != null && pagamento.getDataEstorno() == null) {
                enfileirar(pagamento, "CANCELAR", RegistroLog.SISTEMA,
                        "CLIENTE".equals(origem) ? "PEDIDO_CLIENTE" : "INTERDICAO");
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
    }

    public void solicitarCancelamentoCobranca(Pagamento pagamento) {
        if (pagamento.getMercadoPagoOrderId() != null) {
            enfileirar(pagamento, "CANCELAR", RegistroLog.SISTEMA, "EXPIRACAO");
        }
    }

    public boolean solicitarEstorno(Pagamento pagamento, String origem, String motivo) {
        if (pagamento.getValorTaxa().signum() <= 0 || pagamento.getDataEstorno() != null
                || pagamento.isAprovacaoSimulada()) return false;
        boolean inseriu = enfileirar(pagamento, "ESTORNAR", origem, motivo);
        notificarEstorno(pagamento, "EstornoSolicitado", "Estorno solicitado",
                "Registramos a solicitação de devolução da taxa da reserva #" + pagamento.getReserva().getId()
                + ". A confirmação depende do Mercado Pago.");
        return inseriu;
    }

    private boolean enfileirar(Pagamento pagamento, String operacao, String origem, String motivo) {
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
            default -> "Taxa retida no cancelamento a pedido do cliente.";
        };
        if ("EstornoSolicitado".equals(acao)) detalhes.put("valorSolicitadoEstorno", pagamento.getValorTaxa());
        if ("TaxaRetidaCancelamentoCliente".equals(acao)) detalhes.put("valorRetido", pagamento.getValorTaxa());
        RegistroLog.preencher(log, usuario == null ? RegistroLog.sistema(origem) : RegistroLog.autor(usuario),
                descricao, RegistroLog.status(pagamento), RegistroLog.status(pagamento),
                acao.endsWith("Solicitado") ? "Solicitado" : "Sucesso", detalhes);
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

