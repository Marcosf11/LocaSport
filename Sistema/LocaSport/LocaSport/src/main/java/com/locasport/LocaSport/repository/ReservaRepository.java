
package com.locasport.LocaSport.repository;

import com.locasport.LocaSport.dto.IntervaloAgenda;
import com.locasport.LocaSport.dto.ProximaReservaResponse;
import com.locasport.LocaSport.model.Reserva;
import com.locasport.LocaSport.dto.ReservaPainelResponse;
import com.locasport.LocaSport.dto.ReservasPorDiaResponse;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Lock;
import java.util.Optional;
import java.util.List;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

public interface ReservaRepository extends JpaRepository<Reserva, Long> {

  String FUTURAS = """
      SELECT r FROM Reserva r WHERE r.quadra.id = :quadraId
      AND (r.data > :dia OR (r.data = :dia AND r.Hora_Inicio > :hora))
      AND r.status.id IN (SELECT s.id FROM ReservaStatus s WHERE LOWER(s.descricao) IN ('pendente', 'confirmada'))
      ORDER BY r.id
      """;

  @Query(FUTURAS)
  List<Reserva> futuras(@Param("quadraId") Long quadraId, @Param("dia") LocalDate dia, @Param("hora") LocalTime hora);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query(FUTURAS)
  List<Reserva> futurasComBloqueio(@Param("quadraId") Long quadraId, @Param("dia") LocalDate dia, @Param("hora") LocalTime hora);

  @Query("""
      SELECT new com.locasport.LocaSport.dto.ReservaPainelResponse(
        r.id, r.data, r.Hora_Inicio, r.Hora_Fim, a.id, a.nome, q.id, q.descricao,
        cliente.nome, rs.descricao, r.valor, r.Status_Pagamento
      )
      FROM Reserva r
      JOIN r.quadra q
      JOIN q.arena a
      LEFT JOIN r.usuario cliente
      LEFT JOIN r.status rs
      WHERE (a.administrador.id = :administradorId OR EXISTS (SELECT gestor.id FROM Usuario gestor WHERE gestor.id = :administradorId AND LOWER(gestor.perfil) = 'superadmin')) AND r.data BETWEEN :inicio AND :fim
        AND (:quadraId IS NULL OR q.id = :quadraId)
      ORDER BY r.data, r.Hora_Inicio, r.id
      """)
  List<ReservaPainelResponse> listarNoPeriodo(
      @Param("administradorId") Long administradorId,
      @Param("inicio") LocalDate inicio,
      @Param("fim") LocalDate fim,
      @Param("quadraId") Long quadraId, org.springframework.data.domain.Pageable pagina);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("""
      SELECT r FROM Reserva r
      WHERE r.quadra.id = :quadraId AND r.data = :data
        AND r.Hora_Inicio < :horaFim AND r.Hora_Fim > :horaInicio
        AND r.status.id IN (SELECT s.id FROM ReservaStatus s
                            WHERE LOWER(s.descricao) IN ('pendente', 'confirmada', 'ativo', 'ativa'))
      ORDER BY r.id
      """)
  List<Reserva> afetadasComBloqueio(@Param("quadraId") Long quadraId, @Param("data") LocalDate data,
      @Param("horaInicio") LocalTime horaInicio, @Param("horaFim") LocalTime horaFim);

  @Query("""
      SELECT COUNT(r) > 0
      FROM Reserva r
      WHERE r.quadra.id = :quadraId
        AND r.data = :data
        AND r.Hora_Inicio < :horaFim
        AND r.Hora_Fim > :horaInicio
        AND LOWER(r.status.descricao) IN ('pendente', 'confirmada', 'ativo', 'ativa')
      """)
  boolean existeConflito(
      @Param("quadraId") Long quadraId,
      @Param("data") LocalDate data,
      @Param("horaInicio") LocalTime horaInicio,
      @Param("horaFim") LocalTime horaFim);

  @Query("""
      SELECT new com.locasport.LocaSport.dto.IntervaloAgenda(r.Hora_Inicio, r.Hora_Fim)
      FROM Reserva r
      WHERE r.quadra.id = :quadraId AND r.data = :data
        AND r.Hora_Inicio IS NOT NULL AND r.Hora_Fim IS NOT NULL
        AND LOWER(r.status.descricao) IN ('pendente', 'confirmada', 'ativo', 'ativa')
      """)
  List<IntervaloAgenda> ocupacoesDoDia(@Param("quadraId") Long quadraId, @Param("data") LocalDate data);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT r FROM Reserva r WHERE r.id = :id")
  Optional<Reserva> buscarPorIdComBloqueio(@Param("id") Long id);

  @Query("""
      SELECT r.id
      FROM Reserva r
      WHERE r.status.id IN (SELECT s.id FROM ReservaStatus s WHERE LOWER(s.descricao) = 'pendente')
        AND r.dataExpiracao IS NOT NULL
        AND r.dataExpiracao <= :agora AND r.id > :ultimo
      ORDER BY r.id
      """)
  List<Long> buscarIdsReservasExpiradas(
      @Param("agora") LocalDateTime agora, @Param("ultimo") Long ultimo, org.springframework.data.domain.Pageable pagina);

  @Query("""
      SELECT COUNT(r)
      FROM Reserva r
      WHERE r.data = :data
        AND (r.quadra.arena.administrador.id = :administradorId OR EXISTS (SELECT gestor.id FROM Usuario gestor WHERE gestor.id = :administradorId AND LOWER(gestor.perfil) = 'superadmin'))
        AND LOWER(r.status.descricao) <> 'cancelada'
      """)
  long contarReservasHojePorAdministrador(
      @Param("data") LocalDate data,
      @Param("administradorId") Long administradorId);

  @Query("""
      SELECT COUNT(r)
      FROM Reserva r
      WHERE (r.quadra.arena.administrador.id = :administradorId OR EXISTS (SELECT gestor.id FROM Usuario gestor WHERE gestor.id = :administradorId AND LOWER(gestor.perfil) = 'superadmin'))
        AND LOWER(r.status.descricao) = 'pendente'
      """)
  long contarReservasPendentesPorAdministrador(
      @Param("administradorId") Long administradorId);

  @Query("""
      SELECT new com.locasport.LocaSport.dto.ReservasPorDiaResponse(r.data, COUNT(r))
      FROM Reserva r
      WHERE (r.quadra.arena.administrador.id = :administradorId OR EXISTS (SELECT gestor.id FROM Usuario gestor WHERE gestor.id = :administradorId AND LOWER(gestor.perfil) = 'superadmin'))
        AND r.data BETWEEN :inicio AND :fim
        AND LOWER(r.status.descricao) <> 'cancelada'
      GROUP BY r.data
      ORDER BY r.data
      """)
  List<ReservasPorDiaResponse> contarReservasPorDiaNaSemana(
      @Param("administradorId") Long administradorId,
      @Param("inicio") LocalDate inicio,
      @Param("fim") LocalDate fim);

  @Query("""
      SELECT new com.locasport.LocaSport.dto.ProximaReservaResponse(
          r.id, r.data, r.Hora_Inicio, r.Hora_Fim, u.id, u.nome, q.id, q.descricao, s.id, s.descricao)
      FROM Reserva r JOIN r.quadra q JOIN r.status s LEFT JOIN r.usuario u
      WHERE (q.arena.administrador.id = :administradorId OR EXISTS (SELECT gestor.id FROM Usuario gestor WHERE gestor.id = :administradorId AND LOWER(gestor.perfil) = 'superadmin'))
        AND (
            r.data > :hoje
            OR (r.data = :hoje AND r.Hora_Inicio >= :horaAtual)
        )
        AND LOWER(s.descricao) <> 'cancelada'
      ORDER BY r.data ASC, r.Hora_Inicio ASC, r.id ASC
      """)
  List<ProximaReservaResponse> buscarProximasReservasPorAdministrador(
      @Param("administradorId") Long administradorId,
      @Param("hoje") LocalDate hoje,
      @Param("horaAtual") LocalTime horaAtual, org.springframework.data.domain.Pageable pagina);

  @Query("""
      SELECT r FROM Reserva r
      LEFT JOIN FETCH r.quadra q
      LEFT JOIN FETCH q.arena
      LEFT JOIN FETCH r.status
      WHERE r.usuario.id = :usuarioId
      ORDER BY r.data DESC, r.Hora_Inicio DESC, r.id DESC
      """)
  List<Reserva> minhasReservas(@Param("usuarioId") Long usuarioId);

  @Query(value = """
      SELECT DISTINCT l.reserva_id FROM log_reserva l JOIN reserva r ON r.id=l.reserva_id
      WHERE r.usuario_id=:usuarioId AND l.acao='ExpiracaoAutomatica'
      """, nativeQuery = true)
  java.util.Set<Long> minhasReservasExpiradas(@Param("usuarioId") Long usuarioId);

  @Query("""
      SELECT COUNT(r) > 0 FROM Reserva r
      WHERE r.quadra.id = :quadraId
        AND LOWER(r.status.descricao) IN ('pendente', 'confirmada', 'ativo', 'ativa')
        AND (r.data > :hoje OR (r.data = :hoje AND r.Hora_Fim > :horaAtual))
      """)
  boolean existeReservaEmAberto(
      @Param("quadraId") Long quadraId,
      @Param("hoje") LocalDate hoje,
      @Param("horaAtual") LocalTime horaAtual);
}
