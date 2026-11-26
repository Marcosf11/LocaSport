
package com.locasport.LocaSport.model;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;

@Entity
public class Quadra {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String descricao;

    @Column(length = 80)
    private String modalidade;

    public String getModalidade() {
        return modalidade;
    }

    public void setModalidade(String modalidade) {
        this.modalidade = modalidade;
    }

    @ManyToOne
    @JoinColumn(name = "arena_id")
    private Arena arena;

    @ManyToOne
    @JoinColumn(name = "status_id")
    private QuadraStatus status;

    private String fotoUrl;

    @Column(name = "percentual_taxa_reserva", precision = 5, scale = 2)
    private BigDecimal percentualTaxaReserva;

    @JsonIgnore
    public boolean isExcluida() {
        return status != null && QuadraStatus.Tipo.EXCLUIDA.getDescricao().equalsIgnoreCase(status.getDescricao());
    }

    public Quadra() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getDescricao() {
        return descricao;
    }

    public void setDescricao(String descricao) {
        this.descricao = descricao;
    }

    public Arena getArena() {
        return arena;
    }

    public void setArena(Arena arena) {
        this.arena = arena;
    }

    public QuadraStatus getStatus() {
        return status;
    }

    public void setStatus(QuadraStatus status) {
        this.status = status;
    }

    public String getFotoUrl() {
        return fotoUrl;
    }

    public void setFotoUrl(String fotoUrl) {
        this.fotoUrl = fotoUrl;
    }

    public BigDecimal getPercentualTaxaReserva() {
        return percentualTaxaReserva;
    }

    public void setPercentualTaxaReserva(BigDecimal percentualTaxaReserva) {
        this.percentualTaxaReserva = percentualTaxaReserva;
    }
}
