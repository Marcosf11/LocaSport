package com.locasport.LocaSport.model;

import java.math.BigDecimal;
import java.time.LocalTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

@Entity 
public class Tarifa {
    @Id 
    @GeneratedValue(strategy = GenerationType.IDENTITY)

    private Long id;
    private LocalTime Hora_Inicio;
    private LocalTime HoraFim;
    private BigDecimal Valor;

    @Enumerated(EnumType.STRING)
    @Column(name = "dia_semana", nullable = false)
    private DiaSemana diaSemana;

    @ManyToOne 
    @JoinColumn(name = "quadra_Id")
    private Quadra quadra;
 
    // Indica se a tarifa está disponível para uso pela arena.
    // Tarifas inativas são mantidas para preservar o histórico.
    @Column(name = "fl_ativo", nullable = false)
    private boolean flAtivo = true;

    public boolean isFlAtivo() {
        return flAtivo;
    }

    public void setFlAtivo(boolean flAtivo) {
        this.flAtivo = flAtivo;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public DiaSemana getDiaSemana() {
        return diaSemana;
    }
    
    public void setDiaSemana(DiaSemana diaSemana) {
        this.diaSemana = diaSemana;
    }

    public LocalTime getHora_Inicio() {
        return Hora_Inicio;
    }

    public void setHora_Inicio(LocalTime hora_Inicio) {
        Hora_Inicio = hora_Inicio;
    }

    public LocalTime getHoraFim() {
        return HoraFim;
    }

    public void setHoraFim(LocalTime horaFim) {
        HoraFim = horaFim;
    }

    public BigDecimal getValor() {
        return Valor;
    }

    public void setValor(BigDecimal valor) {
        Valor = valor;
    }

    public Quadra getQuadra() {
        return quadra;
    }

    public void setQuadra(Quadra quadra) {
        this.quadra = quadra;
    }

    
}
