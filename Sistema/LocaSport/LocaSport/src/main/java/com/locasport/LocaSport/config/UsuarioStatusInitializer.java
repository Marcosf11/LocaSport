
package com.locasport.LocaSport.config;

import com.locasport.LocaSport.model.UsuarioStatus;
import com.locasport.LocaSport.repository.UsuarioStatusRepository;

import com.locasport.LocaSport.Service.InicializacaoService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.core.annotation.Order;
import org.springframework.context.annotation.Configuration;

@Configuration
public class UsuarioStatusInitializer {

    @Bean
    @Order(1)
    CommandLineRunner inicializarStatusUsuarios(
            UsuarioStatusRepository repository, InicializacaoService inicializacao) {

        return args -> inicializacao.executar(() -> {
            criarStatusSeNaoExistir(repository, "Ativo");
            criarStatusSeNaoExistir(repository, "Inativo");
            return null;
        });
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
