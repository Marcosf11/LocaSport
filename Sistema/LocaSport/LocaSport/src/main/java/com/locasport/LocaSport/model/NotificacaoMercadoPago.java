package com.locasport.LocaSport.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(
    name = "webhook_mercado_pago",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_webhook_mp_notificacao",
        columnNames = "notificacao_id"
    )
)
public class NotificacaoMercadoPago {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "notificacao_id", nullable = false, length = 120)
    private String notificacaoId;

    @Column(name = "order_id", nullable = false, length = 120)
    private String orderId;

    @Column(name = "tipo", nullable = false, length = 50)
    private String tipo;

    @Column(name = "recebida_em", nullable = false)
    private LocalDateTime recebidaEm;

    @Column(name = "canal", length = 10)
    private String canal;

    @Column(name = "estado_processamento", nullable = false, length = 16)
    private String estadoProcessamento;

    @Column(name = "tentativas", nullable = false)
    private int tentativas;

    @Column(name = "disponivel_em")
    private LocalDateTime disponivelEm;

    protected NotificacaoMercadoPago() {
    }

    public NotificacaoMercadoPago(String notificacaoId, String orderId, String tipo, String canal, LocalDateTime recebidaEm) {
        this.notificacaoId = notificacaoId;
        this.orderId = orderId;
        this.tipo = tipo;
        this.canal = canal;
        this.recebidaEm = recebidaEm;
        this.estadoProcessamento = "PENDENTE";
        this.disponivelEm = recebidaEm;
    }

    public boolean isCheckoutPro() {
        return "CARTAO".equals(canal);
    }

    public int getTentativas() {
        return tentativas;
    }

    public Long getId() {
        return id;
    }

    public String getNotificacaoId() {
        return notificacaoId;
    }

    public void setNotificacaoId(String notificacaoId) {
        this.notificacaoId = notificacaoId;
    }

    public String getOrderId() {
        return orderId;
    }

    public void setOrderId(String orderId) {
        this.orderId = orderId;
    }

    public String getTipo() {
        return tipo;
    }

    public void setTipo(String tipo) {
        this.tipo = tipo;
    }

    public LocalDateTime getRecebidaEm() {
        return recebidaEm;
    }

    public void setRecebidaEm(LocalDateTime recebidaEm) {
        this.recebidaEm = recebidaEm;
    }
}