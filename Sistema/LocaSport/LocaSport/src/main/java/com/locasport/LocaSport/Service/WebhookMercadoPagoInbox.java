package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.config.HorarioLocaSport;
import com.locasport.LocaSport.model.NotificacaoMercadoPago;
import com.locasport.LocaSport.repository.NotificacaoMercadoPagoRepository;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClientException;

@Service
public class WebhookMercadoPagoInbox {
    private static final Logger log = LoggerFactory.getLogger(WebhookMercadoPagoInbox.class);
    private static final int MAX_TENTATIVAS = 10;
    private static final PageRequest LOTE = PageRequest.of(0, 30);

    private final NotificacaoMercadoPagoRepository eventos;
    private final PagamentoService pagamentos;
    private final Clock relogio;
    private final TransactionTemplate transacao;

    public WebhookMercadoPagoInbox(NotificacaoMercadoPagoRepository eventos, PagamentoService pagamentos,
            Clock relogio, TransactionTemplate transacao) {
        this.eventos = eventos;
        this.pagamentos = pagamentos;
        this.relogio = relogio;
        this.transacao = transacao;
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void receber(String orderId, String requestId, String eventoId, String acao,
            boolean checkoutPro, LocalDateTime recebidaEm) {
        String canal = checkoutPro ? "CARTAO" : "PIX";
        // Algumas versões de Orders só fornecem o ID da entrega autenticado pela assinatura.
        String identidade = eventoId.matches("[0-9]{1,30}") ? "evento:" + eventoId : "entrega:" + requestId;
        String chave = canal + ":" + UUID.nameUUIDFromBytes(
                (orderId.toLowerCase(Locale.ROOT) + ":" + identidade).getBytes(StandardCharsets.UTF_8));
        if (eventos.existsByNotificacaoId(chave)) return;
        String tipo = "order.processed".equalsIgnoreCase(acao) ? "order.processed" : "order";
        try {
            eventos.saveAndFlush(new NotificacaoMercadoPago(chave, orderId, tipo, canal, recebidaEm));
        } catch (DataIntegrityViolationException erro) {
            // Uma entrega concorrente pode ter concluído o INSERT antes desta.
            if (!eventos.existsByNotificacaoId(chave)) throw erro;
        }
    }

    @Scheduled(fixedDelay = 10000)
    public void processarPendentes() {
        try {
            int encerradas = eventos.encerrarInterrompidasSemTentativas(agora(), MAX_TENTATIVAS);
            if (encerradas > 0) log.warn("{} webhooks encerrados após interrupção na última tentativa.", encerradas);
        } catch (RuntimeException erro) {
            log.warn("Falha ao recuperar webhooks interrompidos ({}).", erro.getClass().getSimpleName());
        }

        for (NotificacaoMercadoPago evento : eventos.buscarDisponiveis(agora(), LOTE)) {
            try {
                LocalDateTime agora = agora();
                if (evento.getTentativas() < MAX_TENTATIVAS
                        && eventos.adquirir(evento.getId(), evento.getTentativas(), agora, agora.plusMinutes(5)) == 1) {
                    processar(evento);
                }
            } catch (RuntimeException erro) {
                log.warn("Falha ao adquirir ou registrar o webhook {} ({}).", evento.getId(), erro.getClass().getSimpleName());
            }
        }
    }

    private void processar(NotificacaoMercadoPago evento) {
        int tentativa = evento.getTentativas() + 1;
        try {
            var consulta = pagamentos.consultarOrderDaInbox(evento.getOrderId(), evento.isCheckoutPro());
            if ("order.processed".equals(evento.getTipo())
                    && Set.of("created", "processing", "action_required").contains(String.valueOf(consulta.order().get("status")))) {
                throw new RestClientException("A Order notificada ainda está em processamento no provedor.");
            }
            transacao.executeWithoutResult(ignorado -> {
                if (eventos.registrarResultado(evento.getId(), tentativa, "CONCLUIDO", null) == 1) {
                    pagamentos.aplicarOrderDaInbox(consulta);
                }
            });
        } catch (RuntimeException erro) {
            boolean esgotou = tentativa >= MAX_TENTATIVAS;
            LocalDateTime proxima = esgotou ? null : agora().plusSeconds(Math.min(1800, 30L << (tentativa - 1)));
            int alteradas = eventos.registrarResultado(evento.getId(), tentativa, esgotou ? "FALHA_FINAL" : "PENDENTE", proxima);
            if (alteradas == 1 && (tentativa == 1 || esgotou)) {
                log.warn("Webhook {} falhou na tentativa {} ({}).", evento.getId(), tentativa, erro.getClass().getSimpleName());
            }
        }
    }

    private LocalDateTime agora() {
        return HorarioLocaSport.emUtc(relogio.instant());
    }
}
