package com.locasport.LocaSport.model;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

@Entity
public class QuadraStatus {

    public enum Tipo {
        ATIVA("Ativa"),
        INTERDITADA("Interditada"),
        INATIVA("Inativa"),
        EXCLUIDA("Excluída");

        private final String descricao;

        Tipo(String descricao) {
            this.descricao = descricao;
        }

        public String getDescricao() {
            return descricao;
        }
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String descricao;

    public QuadraStatus() {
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

    public Tipo getTipo() {
        if (descricao == null) {
            return null;
        }

        for (Tipo tipo : Tipo.values()) {
            if (tipo.getDescricao().equalsIgnoreCase(descricao.trim())) {
                return tipo;
            }
        }

        throw new IllegalArgumentException(
                "Status de quadra desconhecido: " + descricao);
    }
}