package com.locasport.LocaSport.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;

@Entity
public class Reserva {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private LocalDate data;
    private LocalTime Hora_Inicio;
    private LocalTime Hora_Fim;
    private BigDecimal valor;
    private BigDecimal taxa_Cancelamento;
    private boolean Status_Pagamento;
    private LocalDate Data_Criacao;

    @ManyToOne
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;

    @ManyToOne
    @JoinColumn(name = "quadra_id")
    private Quadra quadra;

    @ManyToOne
    @JoinColumn(name = "status_id")
    private ReservaStatus status;

    @Column(name = "data_expiracao")
    private LocalDateTime dataExpiracao;

    @Column(name = "criada_em")
    private LocalDateTime criadaEm;

    @Column(name = "percentual_taxa_registrado")
    private BigDecimal percentualTaxaRegistrado;

    @Column(name = "valor_taxa_registrado")
    private BigDecimal valorTaxaRegistrado;

    public void registrarValores(LocalDateTime criadaEm, BigDecimal percentual) {
        this.criadaEm = criadaEm;
        this.percentualTaxaRegistrado = percentual;
        this.valorTaxaRegistrado = percentual == null ? null
                : valor.multiply(percentual).movePointLeft(2).setScale(2, java.math.RoundingMode.HALF_UP);
        this.Data_Criacao = criadaEm.toLocalDate();
    }

    public BigDecimal getPercentualTaxaRegistrado() {
        return percentualTaxaRegistrado;
    }

    public BigDecimal valorTaxaRegistrado() {
        return valorTaxaRegistrado;
    }

    public Reserva() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public LocalDate getData() {
        return data;
    }

    public void setData(LocalDate data) {
        this.data = data;
    }

    public LocalTime getHora_Inicio() {
        return Hora_Inicio;
    }

    public void setHora_Inicio(LocalTime hora_Inicio) {
        Hora_Inicio = hora_Inicio;
    }

    public LocalTime getHora_Fim() {
        return Hora_Fim;
    }

    public void setHora_Fim(LocalTime hora_Fim) {
        Hora_Fim = hora_Fim;
    }

    public BigDecimal getValor() {
        return valor;
    }

    public void setValor(BigDecimal valor) {
        this.valor = valor;
    }

    public BigDecimal getTaxa_Cancelamento() {
        return taxa_Cancelamento;
    }

    public void setTaxa_Cancelamento(BigDecimal taxa_Cancelamento) {
        this.taxa_Cancelamento = taxa_Cancelamento;
    }

    public boolean isStatus_Pagamento() {
        return Status_Pagamento;
    }

    public void setStatus_Pagamento(boolean status_Pagamento) {
        Status_Pagamento = status_Pagamento;
    }

    public LocalDate getData_Criacao() {
        return Data_Criacao;
    }

    public void setData_Criacao(LocalDate data_Criacao) {
        Data_Criacao = data_Criacao;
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

    public ReservaStatus getStatus() {
        return status;
    }

    public void setStatus(ReservaStatus status) {
        this.status = status;
    }

    public LocalDateTime getDataExpiracao() {
        return dataExpiracao;
    }
    
    public void setDataExpiracao(LocalDateTime dataExpiracao) {
        this.dataExpiracao = dataExpiracao;
    }
}
