
package com.locasport.LocaSport.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;

@Entity
public class Pagamento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal valorTotal;

    @Column(nullable = false, precision = 5, scale = 2)
    private BigDecimal percentualTaxa;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal valorTaxa;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal valorRestante;

    @Column(name = "mercado_pago_order_id", unique = true)
    private String mercadoPagoOrderId;

    @Column(name = "mercado_pago_payment_id")
    private String mercadoPagoPaymentId;

    @Column(name = "data_expiracao")
    private LocalDateTime dataExpiracao;

    @Column(name = "qr_code_pix", columnDefinition = "TEXT")
    private String qrCodePix;

    @Column(name = "qr_code_base64", columnDefinition = "TEXT")
    private String qrCodeBase64;

    private String metodoPagamento;

    @Column(name = "mercado_pago_checkout_pro")
    private Boolean mercadoPagoCheckoutPro;

    @JsonIgnore
    public boolean isMercadoPagoCheckoutPro() {
        return Boolean.TRUE.equals(mercadoPagoCheckoutPro);
    }

    public void setMercadoPagoCheckoutPro(boolean checkoutPro) {
        this.mercadoPagoCheckoutPro = checkoutPro;
    }

    @JsonIgnore
    @Column(name = "checkout_cartao_url", length = 2048)
    private String checkoutCartaoUrl;

    @JsonIgnore
    public String getCheckoutCartaoUrl() {
        return checkoutCartaoUrl;
    }

    public void setCheckoutCartaoUrl(String checkoutCartaoUrl) {
        this.checkoutCartaoUrl = checkoutCartaoUrl;
    }

    private LocalDateTime dataCriacao;

    private LocalDateTime dataConfirmacao;

    private LocalDateTime dataEstorno;

    @JsonIgnore
    @Column(name = "aprovacao_simulada", nullable = false)
    private boolean aprovacaoSimulada;

    @JsonIgnore
    public boolean isAprovacaoSimulada() {
        return aprovacaoSimulada;
    }

    public void setAprovacaoSimulada(boolean aprovacaoSimulada) {
        this.aprovacaoSimulada = aprovacaoSimulada;
    }

    @ManyToOne
    @JoinColumn(name = "Reserva_Id", nullable = false)
    private Reserva reserva;

    @ManyToOne
    @JoinColumn(name = "status_id", nullable = false)
    private PagamentoStatus status;

    public Pagamento() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public BigDecimal getValorTotal() {
        return valorTotal;
    }

    public void setValorTotal(BigDecimal valorTotal) {
        this.valorTotal = valorTotal;
    }

    public BigDecimal getPercentualTaxa() {
        return percentualTaxa;
    }

    public void setPercentualTaxa(BigDecimal percentualTaxa) {
        this.percentualTaxa = percentualTaxa;
    }

    public BigDecimal getValorTaxa() {
        return valorTaxa;
    }

    public void setValorTaxa(BigDecimal valorTaxa) {
        this.valorTaxa = valorTaxa;
    }

    public BigDecimal getValorRestante() {
        return valorRestante;
    }

    public void setValorRestante(BigDecimal valorRestante) {
        this.valorRestante = valorRestante;
    }

    public String getMetodoPagamento() {
        return metodoPagamento;
    }

    public void setMetodoPagamento(String metodoPagamento) {
        this.metodoPagamento = metodoPagamento;
    }

    public LocalDateTime getDataCriacao() {
        return dataCriacao;
    }

    public void setDataCriacao(LocalDateTime dataCriacao) {
        this.dataCriacao = dataCriacao;
    }

    public LocalDateTime getDataConfirmacao() {
        return dataConfirmacao;
    }

    public void setDataConfirmacao(LocalDateTime dataConfirmacao) {
        this.dataConfirmacao = dataConfirmacao;
    }

    public LocalDateTime getDataEstorno() {
        return dataEstorno;
    }

    public void setDataEstorno(LocalDateTime dataEstorno) {
        this.dataEstorno = dataEstorno;
    }

    public Reserva getReserva() {
        return reserva;
    }

    public void setReserva(Reserva reserva) {
        this.reserva = reserva;
    }

    public PagamentoStatus getStatus() {
        return status;
    }

    public void setStatus(PagamentoStatus status) {
        this.status = status;
    }

    public String getMercadoPagoOrderId() {
        return mercadoPagoOrderId;
    }
    
    public void setMercadoPagoOrderId(String mercadoPagoOrderId) {
        this.mercadoPagoOrderId = mercadoPagoOrderId;
    }
    
    public String getMercadoPagoPaymentId() {
        return mercadoPagoPaymentId;
    }
    
    public void setMercadoPagoPaymentId(String mercadoPagoPaymentId) {
        this.mercadoPagoPaymentId = mercadoPagoPaymentId;
    }
    
    public LocalDateTime getDataExpiracao() {
        return dataExpiracao;
    }
    
    public void setDataExpiracao(LocalDateTime dataExpiracao) {
        this.dataExpiracao = dataExpiracao;
    }
    
    public String getQrCodePix() {
        return qrCodePix;
    }
    
    public void setQrCodePix(String qrCodePix) {
        this.qrCodePix = qrCodePix;
    }
    
    public String getQrCodeBase64() {
        return qrCodeBase64;
    }
    
    public void setQrCodeBase64(String qrCodeBase64) {
        this.qrCodeBase64 = qrCodeBase64;
    }
}
