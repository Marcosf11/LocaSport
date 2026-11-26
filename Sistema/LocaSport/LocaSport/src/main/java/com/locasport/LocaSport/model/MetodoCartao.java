package com.locasport.LocaSport.model;

public enum MetodoCartao {
    CARTAO_CREDITO("credit_card"),
    CARTAO_DEBITO("debit_card");

    private final String tipoMercadoPago;

    MetodoCartao(String tipoMercadoPago) {
        this.tipoMercadoPago = tipoMercadoPago;
    }

    public String getTipoMercadoPago() {
        return tipoMercadoPago;
    }

    public static boolean corresponde(String metodo) {
        return CARTAO_CREDITO.name().equals(metodo) || CARTAO_DEBITO.name().equals(metodo);
    }
}
