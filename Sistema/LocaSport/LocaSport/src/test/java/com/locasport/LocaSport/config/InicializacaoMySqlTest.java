package com.locasport.LocaSport.config;

import com.locasport.LocaSport.Service.InicializacaoService;
import com.locasport.LocaSport.Service.ProtecaoDadosService;
import com.locasport.LocaSport.Service.UsuarioService;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.*;
import java.util.Map;
import java.util.concurrent.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.*;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named = "LOCASPORT_MYSQL_P21_ISOLADO", matches = "true")
class InicializacaoMySqlTest {
    @Test void duasInstanciasCriamUmAdministradorEUmLog() throws Exception {
        var fonte = new DriverManagerDataSource(
                "jdbc:mysql://127.0.0.1:33388/locasport_p21_teste?sslMode=DISABLED", "root", "");
        Flyway.configure().dataSource(fonte).load().migrate();
        var fabrica = new LocalContainerEntityManagerFactoryBean();
        fabrica.setDataSource(fonte);
        fabrica.setPackagesToScan("com.locasport.LocaSport.model", "com.locasport.LocaSport.Service");
        fabrica.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        fabrica.setJpaPropertyMap(Map.of("hibernate.hbm2ddl.auto", "validate",
                "hibernate.physical_naming_strategy", "org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy"));
        fabrica.afterPropertiesSet();
        try (var pool = Executors.newFixedThreadPool(2)) {
            var emf = fabrica.getObject();
            var repos = new JpaRepositoryFactory(SharedEntityManagerCreator.createSharedEntityManager(emf));
            var usuarios = repos.getRepository(UsuarioRepository.class);
            var logs = repos.getRepository(LogUsuarioRepository.class);
            var status = repos.getRepository(UsuarioStatusRepository.class);
            var init = new InicializacaoService(new JpaTransactionManager(emf), usuarios);
            var barreira = new CyclicBarrier(2);
            var protecao = mock(ProtecaoDadosService.class);
            when(protecao.hashSenha(anyString())).thenAnswer(i -> {
                barreira.await(15, TimeUnit.SECONDS);
                return "hash-teste";
            });
            var service = new UsuarioService(usuarios, logs, protecao, status);
            assertEquals(0, usuarios.count());
            Runnable iniciar = () -> init.executar(() -> {
                var u = new Usuario();
                u.setEmail("admin" + Thread.currentThread().threadId() + "@example.invalid");
                u.setNome("Teste");
                u.setCpf("52998224725");
                u.setSenha("Senha!Teste1");
                service.criarAdministradorInicial(u);
                return null;
            });
            var a = pool.submit(iniciar);
            var b = pool.submit(iniciar);
            a.get(40, TimeUnit.SECONDS);
            b.get(40, TimeUnit.SECONDS);
            assertEquals(1, usuarios.count());
            assertTrue(usuarios.existsByPerfilIgnoreCase("Administrador"));
            assertEquals(1, logs.count());
        } finally {
            fabrica.destroy();
        }
    }
}
