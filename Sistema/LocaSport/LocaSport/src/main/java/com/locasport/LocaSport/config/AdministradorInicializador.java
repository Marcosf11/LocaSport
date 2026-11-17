package com.locasport.LocaSport.config;

import org.springframework.stereotype.Component;
import org.springframework.boot.CommandLineRunner;
import com.locasport.LocaSport.Service.UsuarioService;
import org.springframework.beans.factory.annotation.Value;
import com.locasport.LocaSport.model.Usuario;

@Component
public class AdministradorInicializador implements CommandLineRunner {
    private final UsuarioService usuarioService;
    @Value("${ADMIN_INICIAL_NOME:}")
    private String nome;

    @Value("${ADMIN_INICIAL_EMAIL:}")
    private String email;

    @Value("${ADMIN_INICIAL_CPF:}")
    private String cpf;

    @Value("${ADMIN_INICIAL_SENHA:}")
    private String senha;

    public AdministradorInicializador(UsuarioService usuarioService) {
        this.usuarioService = usuarioService;
    }

    @Override
    public void run(String... args) throws Exception {
        if (nome.isBlank() || email.isBlank()
                || cpf.isBlank() || senha.isBlank()) {
            System.out.println(
                    "Administrador inicial não configurado. Nenhum cadastro foi realizado.");
            return;
        }

        Usuario administrador = new Usuario();

        administrador.setNome(nome);
        administrador.setEmail(email);
        administrador.setCpf(cpf);
        administrador.setSenha(senha);

        usuarioService.criarAdministradorInicial(administrador);
    }
}