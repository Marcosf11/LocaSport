package com.locasport.LocaSport.repository;

import com.locasport.LocaSport.model.NotificacaoMercadoPago;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface NotificacaoMercadoPagoRepository extends JpaRepository<NotificacaoMercadoPago, Long> {

    boolean existsByNotificacaoId(String notificacaoId);

    @Query("""
            SELECT n FROM NotificacaoMercadoPago n
            WHERE n.estadoProcessamento IN ('PENDENTE', 'PROCESSANDO') AND n.disponivelEm <= :agora
            ORDER BY n.disponivelEm, n.id
            """)
    List<NotificacaoMercadoPago> buscarDisponiveis(@Param("agora") LocalDateTime agora, Pageable pagina);

    @Modifying
    @Transactional
    @Query("""
            UPDATE NotificacaoMercadoPago n
            SET n.estadoProcessamento = 'PROCESSANDO', n.tentativas = n.tentativas + 1,
                n.disponivelEm = :limite
            WHERE n.id = :id AND n.tentativas = :tentativas
                AND n.estadoProcessamento IN ('PENDENTE', 'PROCESSANDO') AND n.disponivelEm <= :agora
            """)
    int adquirir(@Param("id") Long id, @Param("tentativas") int tentativas,
            @Param("agora") LocalDateTime agora, @Param("limite") LocalDateTime limite);

    @Modifying
    @Transactional
    @Query("""
            UPDATE NotificacaoMercadoPago n SET n.estadoProcessamento = :estado, n.disponivelEm = :disponivelEm
            WHERE n.id = :id AND n.tentativas = :tentativa AND n.estadoProcessamento = 'PROCESSANDO'
            """)
    int registrarResultado(@Param("id") Long id, @Param("tentativa") int tentativa,
            @Param("estado") String estado, @Param("disponivelEm") LocalDateTime disponivelEm);

    @Modifying
    @Transactional
    @Query(value = """
            UPDATE webhook_mercado_pago SET estado_processamento = 'FALHA_FINAL', disponivel_em = NULL
            WHERE estado_processamento = 'PROCESSANDO' AND disponivel_em <= :agora AND tentativas >= :maximo
            ORDER BY disponivel_em, id LIMIT 30
            """, nativeQuery = true)
    int encerrarInterrompidasSemTentativas(@Param("agora") LocalDateTime agora, @Param("maximo") int maximo);
}
