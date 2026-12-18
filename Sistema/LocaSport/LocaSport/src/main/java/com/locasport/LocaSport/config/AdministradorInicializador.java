
package com.locasport.LocaSport.config;

import com.locasport.LocaSport.Service.InicializacaoService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.boot.CommandLineRunner;
import com.locasport.LocaSport.Service.UsuarioService;
import com.locasport.LocaSport.model.Usuario;

@Component
@Order(Ordered.LOWEST_PRECEDENCE)
@ConditionalOnProperty(name = "locasport.bootstrap.superadmin", havingValue = "true")
public class AdministradorInicializador implements CommandLineRunner {

    private final UsuarioService usuarioService;

    private final InicializacaoService inicializacao;

    public AdministradorInicializador(UsuarioService usuarioService, InicializacaoService inicializacao) {
        this.inicializacao = inicializacao;
        this.usuarioService = usuarioService;
    }

    @Override
    public void run(String... args) {

        System.out.println("Iniciando criacao do SuperAdmin...");

        String nome = System.getenv("SUPERADMIN_INICIAL_NOME");
        String email = System.getenv("SUPERADMIN_INICIAL_EMAIL");
        String cpf = System.getenv("SUPERADMIN_INICIAL_CPF");
        String senha = System.getenv("SUPERADMIN_INICIAL_SENHA");

        if (nome == null || nome.isBlank()
                || email == null || email.isBlank()
                || cpf == null || cpf.isBlank()
                || senha == null || senha.isBlank()) {

            System.out.println("ERRO: Variaveis do SuperAdmin nao configuradas.");
            return;
        }

        inicializacao.executar(() -> {
            Usuario administrador = new Usuario();
            administrador.setNome(nome);
            administrador.setEmail(email);
            administrador.setCpf(cpf);
            administrador.setSenha(senha);
            usuarioService.criarAdministradorInicial(administrador);
            return null;
        });
    }
}
