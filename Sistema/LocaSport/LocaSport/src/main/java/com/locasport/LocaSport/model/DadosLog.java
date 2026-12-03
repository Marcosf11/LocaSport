package com.locasport.LocaSport.model;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import java.util.Map;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@MappedSuperclass
public abstract class DadosLog {
    @Column(length = 255)
    private String descricao;
    @Column(name = "estado_anterior", length = 120)
    private String estadoAnterior;
    @Column(name = "estado_posterior", length = 120)
    private String estadoPosterior;
    @Column(length = 40)
    private String origem;
    @Column(length = 40)
    private String resultado;
    @Column(name = "nome_responsavel")
    private String nomeResponsavel;
    @Column(name = "perfil_responsavel", length = 40)
    private String perfilResponsavel;
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> detalhes;

    public void complementar(String descricao, String anterior, String posterior, String origem,
            String resultado, String nome, String perfil, Map<String, Object> detalhes) {
        this.descricao = descricao;
        this.estadoAnterior = anterior;
        this.estadoPosterior = posterior;
        this.origem = origem;
        this.resultado = resultado;
        this.nomeResponsavel = nome;
        this.perfilResponsavel = perfil;
        this.detalhes = detalhes;
    }
}
