package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.controller.ReservaController;
import com.locasport.LocaSport.dto.ProximaReservaResponse;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.*;
import java.time.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.flywaydb.core.Flyway;
import org.hibernate.resource.jdbc.spi.StatementInspector;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.*;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named = "LOCASPORT_MYSQL_P243_ISOLADO", matches = "true")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class HorariosReservasMySqlTest {
    private final LocalContainerEntityManagerFactoryBean fabrica = new LocalContainerEntityManagerFactoryBean();
    private final List<String> sql = new ArrayList<>();
    private static final LocalDate DIA = LocalDate.of(2030, 1, 7);
    private TransactionTemplate tx;
    private ReservaService servico;
    private ReservaController api;

    @BeforeAll
    void preparar() {
        var fonte = new DriverManagerDataSource(
                "jdbc:mysql://127.0.0.1:33388/locasport_p243_teste?createDatabaseIfNotExist=true&sslMode=DISABLED", "root", "");
        Flyway.configure().dataSource(fonte).load().migrate();
        var banco = new JdbcTemplate(fonte);
        banco.update("""
                INSERT INTO usuario(id,email,perfil,nome,tentativas_login) VALUES
                (1,'a@a.invalid','Administrador','A',0),(2,'b@a.invalid','Administrador','B',0),
                (3,'c@a.invalid','Cliente','João',0)
                """);
        banco.update("""
                INSERT INTO arena(id,nome,administrador_id,percentual_taxa_reserva,status_id)
                SELECT id,nome,id,10,(SELECT id FROM arena_status WHERE descricao='Ativa') FROM usuario WHERE id<3
                """);
        banco.update("""
                INSERT INTO quadra(id,descricao,arena_id,status_id)
                SELECT n,CONCAT('Quadra ',n),IF(n=3,2,1),
                  (SELECT id FROM quadra_status WHERE descricao=IF(n=4,'Interditada','Ativa'))
                FROM (SELECT 1 n UNION SELECT 2 UNION SELECT 3 UNION SELECT 4) ids
                """);
        banco.update("""
                INSERT INTO tarifa(quadra_id,dia_semana,hora_inicio,hora_fim,valor,fl_ativo) VALUES
                (1,'SEGUNDA_FEIRA','08:00','18:00',50,1),(1,'SEGUNDA_FEIRA','08:00','18:00',50,0),
                (1,'SEGUNDA_FEIRA','18:00','20:00',0,1),(1,'SEGUNDA_FEIRA','18:00','19:00',60,1)
                """);
        banco.update("""
                INSERT INTO disponibilidade(quadra_id,dia_semana,hora_inicio,hora_fim,disponivel,fl_ativo) VALUES
                (1,'SEGUNDA_FEIRA','09:00','18:00',1,1),(1,'SEGUNDA_FEIRA','08:00','19:00',0,1),
                (1,'SEGUNDA_FEIRA','08:00','19:00',1,0)
                """);
        banco.update("""
                INSERT INTO bloqueio_quadra(quadra_id,data,hora_inicio,hora_fim,motivo,fl_ativo) VALUES
                (1,'2030-01-07','10:30','11:30','Ativo',1),(1,'2030-01-07','09:00','18:00','Inativo',0),
                (1,'2030-01-08','09:00','18:00','Outro dia',1)
                """);
        banco.update("""
                INSERT INTO reserva(id,quadra_id,usuario_id,data,hora_inicio,hora_fim,valor,status_pagamento,status_id,data_expiracao)
                SELECT n,q,3,'2030-01-07',MAKETIME(h,0,0),MAKETIME(h+1,0,0),50,0,
                  (SELECT id FROM reserva_status WHERE descricao=estado),'2029-01-01'
                FROM (SELECT 1 n,1 q,13 h,'Confirmada' estado UNION SELECT 2,1,15,'Pendente'
                  UNION SELECT 3,1,16,'Cancelada' UNION SELECT 4,2,13,'Confirmada'
                  UNION SELECT 5,3,9,'Confirmada') dados
                """);
        fabrica.setDataSource(fonte);
        fabrica.setPackagesToScan("com.locasport.LocaSport.model");
        fabrica.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        fabrica.setJpaPropertyMap(Map.of(
                "hibernate.physical_naming_strategy","org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy",
                "hibernate.session_factory.statement_inspector",(StatementInspector) comando -> {
                    sql.add(comando);
                    return comando;
                }));
        fabrica.afterPropertiesSet();
        var emf = fabrica.getObject();
        tx = new TransactionTemplate(new JpaTransactionManager(emf));
        tx.setReadOnly(true);
        var repos = new JpaRepositoryFactory(SharedEntityManagerCreator.createSharedEntityManager(emf));
        var quadras = repos.getRepository(QuadraRepository.class);
        var reservas = repos.getRepository(ReservaRepository.class);
        var tarifas = new TarifaService(repos.getRepository(TarifaRepository.class),null,quadras);
        var horarios = new DisponibilidadeService(repos.getRepository(DisponibilidadeRepository.class),null,quadras);
        var bloqueios = new BloqueioQuadraService(repos.getRepository(BloqueioQuadraRepository.class),quadras,reservas,null,null);
        servico = new ReservaService(reservas,null,tarifas,horarios,null,quadras,null,null,bloqueios,
                Clock.fixed(Instant.parse("2030-01-07T10:00:00Z"),ZoneOffset.UTC),null);
        var usuarios = mock(UsuarioRepository.class);
        for (long id : List.of(1L,2L)) {
            var admin = new Usuario();
            admin.setId(id);
            admin.setPerfil("Administrador");
            when(usuarios.findById(id)).thenReturn(Optional.of(admin));
        }
        api = new ReservaController(servico,usuarios,null,null);
    }

    @AfterAll void fechar() { fabrica.destroy(); }

    private List<LocalTime> horarios(int duracao) {
        sql.clear();
        var resultado = tx.execute(t -> servico.listarHorariosDisponiveis(1L,DIA,duracao));
        assertEquals(duracao >= 24 ? 1 : 5, sql.size(), sql::toString);
        return resultado;
    }

    private List<ProximaReservaResponse> proximas(int admin, int pagina, int tamanho) {
        var jwt = Jwt.withTokenValue("teste").header("alg","none").subject(Integer.toString(admin)).build();
        sql.clear();
        var resultado = tx.execute(t -> api.buscarProximasReservas(pagina,tamanho,false,jwt));
        assertEquals(1, sql.size());
        assertFalse(sql.getFirst().contains("email"));
        assertFalse(sql.getFirst().contains("telefone"));
        return resultado;
    }

    @Test void bloqueiosParciaisReservasContiguasECanceladas() {
        assertEquals(List.of("09:00","12:00","14:00","16:00","17:00"),
                horarios(1).stream().map(LocalTime::toString).toList());
    }

    @Test void tarifaEJanelaDevemCobrirTodoOPeriodo() {
        assertEquals(List.of(LocalTime.of(16,0)),horarios(2));
        assertTrue(horarios(24).isEmpty());
    }

    @Test void pendenteAindaOcupaAteExpiracaoEfetiva() {
        assertFalse(horarios(1).contains(LocalTime.of(15,0)));
    }

    @Test void outraQuadraNaoHerdaTarifas() {
        sql.clear();
        assertTrue(tx.execute(t -> servico.listarHorariosDisponiveis(2L,DIA,1)).isEmpty());
        assertEquals(2, sql.size());
    }

    @Test void interditadaNaoOfereceHorarios() {
        assertTrue(tx.execute(t -> servico.listarHorariosDisponiveis(4L,DIA,1)).isEmpty());
    }

    @Test void desempataPorIdEPaginaSemRepetir() {
        assertEquals(List.of(1L,4L),proximas(1,0,2).stream().map(ProximaReservaResponse::id).toList());
        assertEquals(List.of(2L),proximas(1,1,2).stream().map(ProximaReservaResponse::id).toList());
    }

    @Test void isolaAdministradorEExcluiCanceladas() {
        assertEquals(List.of(5L),proximas(2,0,25).stream().map(ProximaReservaResponse::id).toList());
        assertEquals(List.of(1L,4L,2L),proximas(1,0,25).stream().map(ProximaReservaResponse::id).toList());
    }

    @Test void preservaCamposDoPainel() {
        var item = proximas(1,0,25).getFirst();
        assertEquals("João",item.usuario().nome());
        assertEquals("Quadra 1",item.quadra().descricao());
        assertEquals("Confirmada",item.status().descricao());
        assertEquals(LocalTime.of(13,0),item.inicio());
    }

    @Test void rejeitaPaginaAcimaDoLimite() {
        assertEquals(400,assertThrows(ResponseStatusException.class,() -> proximas(1,0,101)).getStatusCode().value());
    }
}
