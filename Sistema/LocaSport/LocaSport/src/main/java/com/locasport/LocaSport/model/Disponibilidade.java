package com.locasport.LocaSport.model;

import java.time.LocalTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;

@Entity 
public class Disponibilidade {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)

    private Long id;
    private String Dia_semana;
    private LocalTime Hora_Inicio;
    private LocalTime HoraFim;
    private boolean disponivel;

    @ManyToOne
    @JoinColumn(name = "quadra_id")
    private Quadra quadra;

    @Column(name = "fl_ativo", nullable = false)
    private boolean flAtivo = true;

    public Disponibilidade() {

    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getDia_semana() {
        return Dia_semana;
    }

    public void setDia_semana(String dia_semana) {
        Dia_semana = dia_semana;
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

    public boolean isDisponivel() {
        return disponivel;
    }

    public void setDisponivel(boolean disponivel) {
        this.disponivel = disponivel;
    }

    public Quadra getQuadra() {
        return quadra;
    }

    public void setQuadra(Quadra quadra) {
        this.quadra = quadra;
    }

    public boolean isFlAtivo() {
        return flAtivo;
    }
    
    public void setFlAtivo(boolean flAtivo) {
        this.flAtivo = flAtivo;
    }
    
}
