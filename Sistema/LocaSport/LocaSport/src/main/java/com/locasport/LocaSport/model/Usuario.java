package com.locasport.LocaSport.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.hibernate.annotations.DynamicUpdate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Embedded;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.FetchType;
import java.time.LocalDateTime;

@Entity
@DynamicUpdate
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String nome;

    private String email;

    private String Telefone;

    @Embedded
    @JsonIgnore
    private EnderecoUsuario enderecoConta;

    @JsonIgnore
    public EnderecoUsuario getEnderecoConta() {
        return enderecoConta;
    }

    public void setEnderecoConta(EnderecoUsuario enderecoConta) {
        this.enderecoConta = enderecoConta;
    }

    @JsonIgnore 
    @Column(name = "tentativas_login", nullable = false)
    private Integer tentativasLogin = 0;

    @JsonIgnore 
    @Column(name = "bloqueado_ate")
    private LocalDateTime bloqueadoAte;

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String senha;

    @JsonIgnore
    @Column(name = "versao_sessao")
    private Long versaoSessao;

    @JsonIgnore
    @Column(name = "tentativas_troca_senha")
    private Integer tentativasTrocaSenha;

    @JsonIgnore
    @Column(name = "janela_troca_senha_ate")
    private LocalDateTime janelaTrocaSenhaAte;

    private String perfil;

    public long getVersaoSessao() {
        return versaoSessao == null ? 0 : versaoSessao;
    }

    public void revogarSessoes() {
        versaoSessao = getVersaoSessao() + 1;
    }

    public int getTentativasTrocaSenha() {
        return tentativasTrocaSenha == null ? 0 : tentativasTrocaSenha;
    }

    public LocalDateTime getJanelaTrocaSenhaAte() {
        return janelaTrocaSenhaAte;
    }

    public void registrarTentativasTrocaSenha(int tentativas, LocalDateTime janelaAte) {
        tentativasTrocaSenha = tentativas;
        janelaTrocaSenhaAte = janelaAte;
    }

    // Armazena o CPF criptografado.
    @Column(name = "cpf", length = 100)
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String cpf;

    // Índice HMAC para pesquisar o CPF sem descriptografar os registros.
    @Column(name = "cpf_indice", unique = true, length = 64)
    @JsonIgnore
    private String cpfIndice;

    @ManyToOne
    @JoinColumn(name = "status_id")
    private UsuarioStatus status;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "administrador_id")
    @JsonIgnore
    private Usuario administrador;

    public Usuario() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getNome() {
        return nome;
    }

    public void setNome(String nome) {
        this.nome = nome;
    }

    public String getEmail() {
        return email;
    }

    public String getTelefone() {
        return Telefone;
    }

    public void setTelefone(String Telefone) {
        this.Telefone = Telefone;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    public String getSenha() {
        return senha;
    }

    public void setSenha(String senha) {
        this.senha = senha;
    }

    public String getPerfil() {
        return perfil;
    }

    public void setPerfil(String perfil) {
        this.perfil = perfil;
    }

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    public String getCpf() {
        return cpf;
    }

    public void setCpf(String cpf) {
        this.cpf = cpf;
    }

    @JsonIgnore
    public String getCpfIndice() {
        return cpfIndice;
    }

    public void setCpfIndice(String cpfIndice) {
        this.cpfIndice = cpfIndice;
    }

    public UsuarioStatus getStatus() {
        return status;
    }

    public void setStatus(UsuarioStatus status) {
        this.status = status;
    }

    public Usuario getAdministrador() {
        return administrador;
    }

    public void setAdministrador(Usuario administrador) {
        this.administrador = administrador;
    }

    public int getTentativasLogin() {
        return tentativasLogin;
    }
    
    public void setTentativasLogin(int tentativasLogin) {
        this.tentativasLogin = tentativasLogin;
    }
    
    public LocalDateTime getBloqueadoAte() {
        return bloqueadoAte;
    }
    
    public void setBloqueadoAte(LocalDateTime bloqueadoAte) {
        this.bloqueadoAte = bloqueadoAte;
    }
}