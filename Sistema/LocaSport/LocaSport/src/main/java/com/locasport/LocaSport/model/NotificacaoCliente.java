package com.locasport.LocaSport.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "notificacao_cliente",
        uniqueConstraints = @UniqueConstraint(name = "uk_notificacao_reserva_evento",
                columnNames = {"reserva_id", "tipo", "chave_evento"}),
        indexes = {
            @Index(name = "ix_notificacao_usuario_data", columnList = "usuario_id,data_criacao,id"),
            @Index(name = "ix_notificacao_usuario_lida", columnList = "usuario_id,lida")
        })
public class NotificacaoCliente {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reserva_id")
    private Reserva reserva;

    @Column(name = "chave_evento", nullable = false)
    private long chaveEvento;

    @Column(nullable = false, length = 50)
    private String tipo;

    @Column(nullable = false, length = 120)
    private String titulo;

    @Column(nullable = false, length = 1200)
    private String mensagem;

    @Column(name = "data_criacao", nullable = false)
    private LocalDateTime dataCriacao;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean lida;

    protected NotificacaoCliente() {}
}

