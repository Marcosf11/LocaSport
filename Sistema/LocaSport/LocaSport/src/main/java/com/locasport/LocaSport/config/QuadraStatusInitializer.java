
package com.locasport.LocaSport.config;

import com.locasport.LocaSport.model.QuadraStatus;
import com.locasport.LocaSport.repository.QuadraStatusRepository;

import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class QuadraStatusInitializer {

    @Bean
    CommandLineRunner inicializarStatusQuadras(
            QuadraStatusRepository repository) {

        return args -> {
            criarSeNaoExistir(
                    repository, QuadraStatus.Tipo.ATIVA.getDescricao());

            criarSeNaoExistir(
                    repository, QuadraStatus.Tipo.INTERDITADA.getDescricao());

            criarSeNaoExistir(
                    repository, QuadraStatus.Tipo.INATIVA.getDescricao());

            criarSeNaoExistir(
                    repository, QuadraStatus.Tipo.EXCLUIDA.getDescricao());
        };
    }

    private void criarSeNaoExistir(
            QuadraStatusRepository repository,
            String descricao) {

        boolean existe = repository.findAll().stream()
                .anyMatch(status ->
                        status.getDescricao() != null
                        && status.getDescricao()
                                .equalsIgnoreCase(descricao));

        if (!existe) {
            QuadraStatus status = new QuadraStatus();
            status.setDescricao(descricao);
            repository.save(status);
        }
    }
}
