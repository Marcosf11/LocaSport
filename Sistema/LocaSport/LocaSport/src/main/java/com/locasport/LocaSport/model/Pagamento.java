package com.locasport.LocaSport.model;

import java.time.LocalDate;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;

import java.math.BigDecimal;

@Entity 
public class Pagamento {
    @Id 
    @GeneratedValue(strategy = GenerationType.IDENTITY)

    private Long id;
    private BigDecimal Valor;
    private LocalDate Data_Pagamento;
    private boolean status;
    private LocalDate Data_Estorno;

    @ManyToOne 
    @JoinColumn(name = "Reserva_Id")
    private Reserva reserva;

    public Pagamento() {

    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public BigDecimal getValor() {
        return Valor;
    }

    public void setValor(BigDecimal valor) {
        Valor = valor;
    }

    public LocalDate getData_Pagamento() {
        return Data_Pagamento;
    }

    public void setData_Pagamento(LocalDate data_Pagamento) {
        Data_Pagamento = data_Pagamento;
    }

    public boolean isStatus() {
        return status;
    }

    public void setStatus(boolean status) {
        this.status = status;
    }

    public LocalDate getData_Estorno() {
        return Data_Estorno;
    }

    public void setData_Estorno(LocalDate data_Estorno) {
        Data_Estorno = data_Estorno;
    }

    public Reserva getReserva() {
        return reserva;
    }

    public void setReserva(Reserva reserva) {
        this.reserva = reserva;
    }

    

}
