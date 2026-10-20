package com.locasport.LocaSport.repository;

import com.locasport.LocaSport.model.NotificacaoMercadoPago;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificacaoMercadoPagoRepository
        extends JpaRepository<NotificacaoMercadoPago, Long> {

    boolean existsByNotificacaoId(String notificacaoId);
}