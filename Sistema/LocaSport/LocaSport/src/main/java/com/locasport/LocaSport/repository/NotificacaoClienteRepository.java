package com.locasport.LocaSport.repository;

import com.locasport.LocaSport.dto.NotificacaoClienteResponse;
import com.locasport.LocaSport.model.NotificacaoCliente;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificacaoClienteRepository extends JpaRepository<NotificacaoCliente, Long> {
    @Query("""
            SELECT new com.locasport.LocaSport.dto.NotificacaoClienteResponse(
                n.id, r.id, n.tipo, n.titulo, n.mensagem, n.dataCriacao, n.lida)
            FROM NotificacaoCliente n LEFT JOIN n.reserva r
            WHERE n.usuario.id = :usuario AND substring(n.tipo, 1, 6) <> 'ADMIN_' ORDER BY n.dataCriacao DESC, n.id DESC
            """)
    List<NotificacaoClienteResponse> listar(@Param("usuario") Long usuario);

    @Modifying
    @Query("""
            UPDATE NotificacaoCliente n SET n.lida = true
            WHERE n.usuario.id = :usuario AND substring(n.tipo, 1, 6) <> 'ADMIN_' AND n.lida = false AND (:id IS NULL OR n.id = :id)
            """)
    void marcarLidas(@Param("usuario") Long usuario, @Param("id") Long id);
}

