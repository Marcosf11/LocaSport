
package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.config.HorarioLocaSport;

import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.locasport.LocaSport.model.BloqueioQuadra;
import com.locasport.LocaSport.model.Quadra;
import com.locasport.LocaSport.model.Reserva;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.BloqueioQuadraRepository;
import com.locasport.LocaSport.repository.QuadraRepository;
import com.locasport.LocaSport.repository.ReservaRepository;

@Service
public class BloqueioQuadraService {

    private final BloqueioQuadraRepository bloqueioRepository;
    private final QuadraRepository quadraRepository;
    private final ReservaRepository reservaRepository;

    public BloqueioQuadraService(
            BloqueioQuadraRepository bloqueioRepository,
            QuadraRepository quadraRepository,
            ReservaRepository reservaRepository) {

        this.bloqueioRepository = bloqueioRepository;
        this.quadraRepository = quadraRepository;
        this.reservaRepository = reservaRepository;
    }

    @Transactional
    public BloqueioQuadra salvar(
            BloqueioQuadra bloqueio,
            Usuario usuario) {

        validarAdministrador(usuario);

        if (bloqueio == null
                || bloqueio.getQuadra() == null
                || bloqueio.getQuadra().getId() == null) {
            throw new IllegalArgumentException(
                    "Informe a quadra do bloqueio.");
        }

        if (bloqueio.getData() == null
                || bloqueio.getHoraInicio() == null
                || bloqueio.getHoraFim() == null) {
            throw new IllegalArgumentException(
                    "Informe a data e os horários do bloqueio.");
        }

        if (!bloqueio.getHoraFim().isAfter(bloqueio.getHoraInicio())) {
            throw new IllegalArgumentException(
                    "O horário final deve ser posterior ao inicial.");
        }

        if (bloqueio.getData().isBefore(HorarioLocaSport.hoje())) {
            throw new IllegalArgumentException(
                    "Não é possível cadastrar bloqueios em datas passadas.");
        }

        if (bloqueio.getMotivo() == null
                || bloqueio.getMotivo().isBlank()) {
            throw new IllegalArgumentException(
                    "Informe o motivo do bloqueio.");
        }

        Quadra quadra = buscarQuadraDoAdministrador(
                bloqueio.getQuadra().getId(), usuario);

        bloqueio.setQuadra(quadra);

        Long quadraId = quadra.getId();

        boolean existeBloqueio = bloqueioRepository.existeConflito(
                quadraId,
                bloqueio.getData(),
                bloqueio.getHoraInicio(),
                bloqueio.getHoraFim());

        if (existeBloqueio) {
            throw new IllegalArgumentException(
                    "Já existe um bloqueio nesse período.");
        }

        boolean existeReserva = reservaRepository.existeConflito(
                quadraId,
                bloqueio.getData(),
                bloqueio.getHoraInicio(),
                bloqueio.getHoraFim());

        if (existeReserva) {
            throw new IllegalArgumentException(
                    "Não é possível bloquear esse período: "
                    + "já existe uma reserva.");
        }

        bloqueio.setFlAtivo(true);

        return bloqueioRepository.save(bloqueio);
    }

    public List<BloqueioQuadra> listarPorQuadra(
            Long quadraId,
            Usuario usuario) {

        validarAdministrador(usuario);

        buscarQuadraDoAdministrador(quadraId, usuario);

        return bloqueioRepository
                .findByQuadraIdAndFlAtivoTrueOrderByDataAscHoraInicioAsc(
                        quadraId);
    }

    @Transactional
    public void excluir(Long id, Usuario usuario) {

        validarAdministrador(usuario);

        BloqueioQuadra bloqueio = bloqueioRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Bloqueio não encontrado."));

        if (bloqueio.getQuadra() == null
                || bloqueio.getQuadra().getId() == null) {
            throw new IllegalStateException(
                    "O bloqueio não possui uma quadra válida.");
        }

        buscarQuadraDoAdministrador(
                bloqueio.getQuadra().getId(), usuario);

        if (!bloqueio.isFlAtivo()) {
            throw new IllegalArgumentException(
                    "Esse bloqueio já está inativo.");
        }

        bloqueio.setFlAtivo(false);
        bloqueioRepository.save(bloqueio);
    }

    public void validarBloqueio(Reserva reserva) {

        boolean existeBloqueio = bloqueioRepository.existeConflito(
                reserva.getQuadra().getId(),
                reserva.getData(),
                reserva.getHora_Inicio(),
                reserva.getHora_Fim()
        );

        if (existeBloqueio) {
            throw new IllegalArgumentException(
                    "A quadra está bloqueada nesse dia e horário.");
        }
    }

    private void validarAdministrador(Usuario usuario) {

        if (usuario == null || usuario.getId() == null) {
            throw new IllegalArgumentException(
                    "Usuário autenticado não informado.");
        }

        if (usuario.getPerfil() == null
                || !"Administrador".equalsIgnoreCase(usuario.getPerfil())) {
            throw new IllegalArgumentException(
                    "Somente administradores podem gerenciar bloqueios.");
        }
    }

    private Quadra buscarQuadraDoAdministrador(
            Long quadraId,
            Usuario usuario) {

        if (quadraId == null) {
            throw new IllegalArgumentException(
                    "A quadra deve ser informada.");
        }

        Quadra quadra = quadraRepository.findById(quadraId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Quadra não encontrada."));

        if (quadra.getArena() == null
                || quadra.getArena().getAdministrador() == null
                || !usuario.getId().equals(
                        quadra.getArena().getAdministrador().getId())) {

            throw new IllegalArgumentException(
                    "Você não tem permissão para gerenciar "
                    + "bloqueios desta quadra.");
        }

        return quadra;
    }
}
