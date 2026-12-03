package com.locasport.LocaSport.model;

import java.time.LocalDateTime;

import jakarta.persistence.*;

@Entity
public class LogQuadra extends DadosLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long Id;

    private String acao;

    @jakarta.persistence.Column(length = 500)
    private String motivo;

    public String getMotivo() {
        return motivo;
    }

    public void setMotivo(String motivo) {
        this.motivo = motivo;
    }

    private LocalDateTime data_hora;

    @ManyToOne
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;

    @ManyToOne
    @JoinColumn(name = "quadra_id", nullable = true)
    private Quadra quadra;

    @Column(name = "quadra_id_registro")
    private Long quadraId;

    @Column(name = "descricao_quadra_registro")
    private String descricaoQuadra;

    

    public LogQuadra() {
    }

    public Long getId() {
        return Id;
    }

    public void setId(Long id) {
        this.Id = id;
    }

    public String getAcao() {
        return acao;
    }

    public void setAcao(String acao) {
        this.acao = acao;
    }

    public LocalDateTime getData_hora() {
        return data_hora;
    }

    public void setData_hora(LocalDateTime data_hora) {
        this.data_hora = data_hora;
    }

    public Usuario getUsuario() {
        return usuario;
    }

    public void setUsuario(Usuario usuario) {
        this.usuario = usuario;
    }

    public Quadra getQuadra() {
        return quadra;
    }

    public void setQuadra(Quadra quadra) {
        this.quadra = quadra;
    }

    public Long getQuadraId() {
        return quadraId;
    }

    public void setQuadraId(Long quadraId) {
        this.quadraId = quadraId;
    }

    public String getDescricaoQuadra() {
        return descricaoQuadra;
    }

    public void setDescricaoQuadra(String descricaoQuadra) {
        this.descricaoQuadra = descricaoQuadra;
    }
}
