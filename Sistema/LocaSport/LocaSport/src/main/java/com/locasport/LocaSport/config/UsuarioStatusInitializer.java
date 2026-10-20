
package com.locasport.LocaSport.config;

import com.locasport.LocaSport.model.UsuarioStatus;
import com.locasport.LocaSport.repository.UsuarioStatusRepository;

import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class UsuarioStatusInitializer {

    @Bean
    CommandLineRunner inicializarStatusUsuarios(
            UsuarioStatusRepository repository) {

        return args -> {
            criarStatusSeNaoExistir(repository, "Ativo");
            criarStatusSeNaoExistir(repository, "Inativo");
        };
    }

    private void criarStatusSeNaoExistir(
            UsuarioStatusRepository repository,
            String descricao) {

        if (repository.findByDescricaoIgnoreCase(descricao).isEmpty()) {
            UsuarioStatus status = new UsuarioStatus();
            status.setDescricao(descricao);
            repository.save(status);
        }
    }
}
