package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.config.HorarioLocaSport;
import com.locasport.LocaSport.model.*;
import java.time.temporal.TemporalAccessor;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

public final class RegistroLog {
    public static final String INDETERMINADA = "Indeterminada";
    public static final String SISTEMA = "Sistema";
    public static final String WEBHOOK = "Webhook Mercado Pago";

    private RegistroLog() {}

    public record Autor(String nome, String perfil, String origem) {}

    public static Autor autor(Usuario usuario) {
        return usuario == null ? new Autor(null, null, INDETERMINADA)
                : new Autor(usuario.getNome(), usuario.getPerfil(), INDETERMINADA);
    }

    public static Autor sistema(String origem) {
        return new Autor(SISTEMA, SISTEMA, origem);
    }

    public static void preencher(DadosLog log, Autor autor, String descricao, String anterior,
            String posterior, String resultado, Map<String, Object> detalhes) {
        log.complementar(descricao, anterior, posterior, autor.origem(), resultado,
                autor.nome(), autor.perfil(), detalhes);
    }

    public static Map<String, Object> dados(Object... pares) {
        Map<String, Object> dados = new LinkedHashMap<>();
        for (int i = 0; i < pares.length; i += 2) {
            Object valor = pares[i + 1];
            if (valor instanceof TemporalAccessor || valor instanceof Enum<?>) valor = valor.toString();
            dados.put((String) pares[i], valor);
        }
        return dados;
    }

    public static Map<String, Object> alteracoes(Map<String, Object> antes, Map<String, Object> depois) {
        Map<String, Object> alteracoes = new LinkedHashMap<>();
        depois.forEach((campo, valor) -> {
            if (!Objects.equals(antes.get(campo), valor)) {
                alteracoes.put(campo, dados("anterior", antes.get(campo), "posterior", valor));
            }
        });
        return alteracoes;
    }

    public static String estado(Map<String, Object> dados) {
        return (String) dados.get("status");
    }

    public static String ativo(boolean ativo) {
        return ativo ? "Ativo" : "Inativo";
    }

    public static Map<String, Object> arena(Arena arena) {
        return arena == null ? dados() : dados("arenaId", arena.getId(), "arenaNome", arena.getNome());
    }

    public static Map<String, Object> quadra(Quadra quadra) {
        if (quadra == null) return dados();
        var dados = arena(quadra.getArena());
        dados.putAll(dados("quadraId", quadra.getId(), "quadraNome", quadra.getDescricao(),
                "status", quadra.getStatus() == null ? null : quadra.getStatus().getDescricao(),
                "modalidade", quadra.getModalidade(), "percentualTaxa", quadra.getPercentualTaxaReserva()));
        return dados;
    }

    public static Map<String, Object> disponibilidade(Disponibilidade item) {
        var dados = quadra(item.getQuadra());
        dados.putAll(dados("disponibilidadeId", item.getId(), "diaSemana", item.getDiaSemana(),
                "inicio", item.getHoraInicio(), "fim", item.getHoraFim(),
                "status", ativo(item.isFlAtivo()), "disponivel", item.isDisponivel()));
        return dados;
    }

    public static Map<String, Object> tarifa(Tarifa tarifa, Quadra quadra) {
        var dados = quadra(quadra);
        dados.putAll(dados("tarifaId", tarifa.getId(), "diaSemana", tarifa.getDiaSemana(),
                "inicio", tarifa.getHora_Inicio(), "fim", tarifa.getHoraFim(),
                "status", ativo(tarifa.isFlAtivo()), "valor", tarifa.getValor()));
        return dados;
    }

    public static Map<String, Object> reserva(Reserva reserva) {
        if (reserva == null) return dados();
        var dados = quadra(reserva.getQuadra());
        Usuario cliente = reserva.getUsuario();
        var taxa = reserva.valorTaxaRegistrado();
        var valor = reserva.getValor();
        dados.putAll(dados("reservaId", reserva.getId(), "clienteId", cliente == null ? null : cliente.getId(),
                "clienteNome", cliente == null ? null : cliente.getNome(), "data", reserva.getData(),
                "inicio", reserva.getHora_Inicio(), "fim", reserva.getHora_Fim(),
                "valorTotal", valor, "percentualTaxa", reserva.getPercentualTaxaRegistrado(),
                "valorCobrado", taxa, "valorRestante", taxa == null || valor == null ? null : valor.subtract(taxa),
                "status", status(reserva)));
        return dados;
    }

    public static Map<String, Object> pagamento(Pagamento pagamento) {
        var dados = reserva(pagamento.getReserva());
        dados.putAll(dados("pagamentoId", pagamento.getId(), "orderId", identificadorExterno(pagamento.getMercadoPagoOrderId()),
                "pagamentoExternoId", identificadorExterno(pagamento.getMercadoPagoPaymentId()), "forma", pagamento.getMetodoPagamento(),
                "valorTotal", pagamento.getValorTotal(), "percentualTaxa", pagamento.getPercentualTaxa(),
                "valorCobrado", pagamento.getValorTaxa(), "valorRestante", pagamento.getValorRestante(),
                "simulado", pagamento.isAprovacaoSimulada(), "status", status(pagamento)));
        return dados;
    }

    public static LogReserva logReserva(Reserva reserva, Usuario responsavel, Autor autor, String acao,
            String descricao, String anterior, Map<String, Object> complemento) {
        LogReserva log = new LogReserva();
        log.setReserva(reserva);
        log.setUsuario(responsavel);
        log.setAcao(acao);
        log.setData_hora(HorarioLocaSport.agoraUtc());
        var detalhes = reserva(reserva);
        detalhes.putAll(complemento);
        preencher(log, autor, descricao, anterior, status(reserva), "Sucesso", detalhes);
        return log;
    }

    public static LogPagamento logPagamento(Pagamento pagamento, Usuario responsavel, Autor autor,
            String acao, String descricao, String anterior, String resultado, Map<String, Object> complemento) {
        LogPagamento log = new LogPagamento();
        log.setPagamento(pagamento);
        log.setUsuario(responsavel);
        log.setAcao(acao);
        log.setData_hora(HorarioLocaSport.agoraUtc());
        var detalhes = pagamento(pagamento);
        detalhes.putAll(complemento);
        preencher(log, autor, descricao, anterior, status(pagamento), resultado, detalhes);
        return log;
    }

    public static String identificadorExterno(Object valor) {
        if (!(valor instanceof String || valor instanceof Number)) return null;
        String id = valor.toString();
        return id.matches("[A-Za-z0-9_-]{1,120}") ? id : null;
    }

    public static String status(Reserva reserva) {
        return reserva.getStatus() == null ? null : reserva.getStatus().getDescricao();
    }

    public static String status(Pagamento pagamento) {
        return pagamento.getStatus() == null ? null : pagamento.getStatus().getDescricao();
    }

    public static String status(Usuario usuario) {
        return usuario.getStatus() == null ? null : usuario.getStatus().getDescricao();
    }
}
