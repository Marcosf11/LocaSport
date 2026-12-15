
package com.locasport.LocaSport.config;

import org.springframework.stereotype.Component;
import org.springframework.boot.CommandLineRunner;
import com.locasport.LocaSport.Service.UsuarioService;
import com.locasport.LocaSport.model.Usuario;

@Component
public class AdministradorInicializador implements CommandLineRunner {

    private final UsuarioService usuarioService;

    public AdministradorInicializador(UsuarioService usuarioService) {
        this.usuarioService = usuarioService;
    }

    @Override
    public void run(String... args) {

        System.out.println("Iniciando criacao do administrador...");

        String nome = System.getenv("ADMIN_INICIAL_NOME");
        String email = System.getenv("ADMIN_INICIAL_EMAIL");
        String cpf = System.getenv("ADMIN_INICIAL_CPF");
        String senha = System.getenv("ADMIN_INICIAL_SENHA");

        if (nome == null || nome.isBlank()
                || email == null || email.isBlank()
                || cpf == null || cpf.isBlank()
                || senha == null || senha.isBlank()) {

            System.out.println("ERRO: Variaveis do administrador nao configuradas.");
            return;
        }

        Usuario administrador = new Usuario();
        administrador.setNome(nome);
        administrador.setEmail(email);
        administrador.setCpf(cpf);
        administrador.setSenha(senha);

        try {
            usuarioService.criarAdministradorInicial(administrador);
            System.out.println("Processo de administrador concluido.");
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger(AdministradorInicializador.class)
                    .error("Falha na inicialização do administrador ({})", e.getClass().getSimpleName());
        }
    }
}
