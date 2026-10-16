
package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.model.*;
import com.locasport.LocaSport.repository.*;

import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PagamentoService {

    private final PagamentoRepository pagamentoRepository;
    private final LogPagamentoRepository logPagamentoRepository;
    private final PagamentoStatusRepository pagamentoStatusRepository;
    private final ReservaRepository reservaRepository;
    private final ReservaStatusRepository reservaStatusRepository;
    private final LogReservaRepository logReservaRepository;

    public PagamentoService(
            PagamentoRepository pagamentoRepository,
            LogPagamentoRepository logPagamentoRepository,
            PagamentoStatusRepository pagamentoStatusRepository,
            ReservaRepository reservaRepository,
            ReservaStatusRepository reservaStatusRepository) {

        this.pagamentoRepository = pagamentoRepository;
        this.logPagamentoRepository = logPagamentoRepository;
        this.pagamentoStatusRepository = pagamentoStatusRepository;
        this.reservaRepository = reservaRepository;
        this.reservaStatusRepository = reservaStatusRepository;
        this.logReservaRepository = logReservaRepository;
    }

    @Transactional
    public Pagamento salvar(Pagamento pagamento, Usuario usuario) {

        if (pagamento == null || pagamento.getReserva() == null
                || pagamento.getReserva().getId() == null) {
            throw new IllegalArgumentException(
                    "Informe uma reserva já cadastrada.");
        }

        validarUsuario(usuario);

        Reserva reserva = reservaRepository.buscarPorIdComBloqueio(
                pagamento.getReserva().getId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Reserva não encontrada."));

        validarProprietarioReserva(reserva, usuario);

        if(reserva.getStatus() == null || !"Pendente".equalsIgnoreCase(reserva.getStatus().getDescricao())) {
                throw new IllegalArgumentException("Só é possível pagar uma reserva pendente");
        }

        boolean pagamentoPendente =
        pagamentoRepository.existsByReserva_IdAndStatus_DescricaoIgnoreCase(
        reserva.getId(), "Pendente");

        boolean pagamentoAprovado =
                pagamentoRepository.existsByReserva_IdAndStatus_DescricaoIgnoreCase(
                        reserva.getId(), "Aprovado");

        if (pagamentoPendente) {
        throw new IllegalArgumentException(
                "Esta reserva já possui um pagamento pendente.");
        }

        if (pagamentoAprovado) {
        throw new IllegalArgumentException(
                "Esta reserva já possui um pagamento aprovado.");
        }

        if (reserva.getValor() == null
                || reserva.getValor().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                    "A reserva precisa possuir um valor válido.");
        }

        if (reserva.getQuadra() == null
                || reserva.getQuadra().getArena() == null) {
            throw new IllegalArgumentException(
                    "A reserva precisa estar vinculada a uma arena.");
        }

        BigDecimal percentual =
                reserva.getQuadra().getArena().getPercentualTaxaReserva();

        if (percentual == null
                || percentual.compareTo(BigDecimal.ZERO) < 0
                || percentual.compareTo(new BigDecimal("100")) > 0) {
            throw new IllegalArgumentException(
                    "O percentual deve estar entre 0 e 100.");
        }

        if (percentual.compareTo(BigDecimal.ZERO) == 0) {
            throw new IllegalArgumentException(
                    "A taxa é 0%. A reserva deve seguir o fluxo sem pagamento antecipado.");
        }

        String metodo = pagamento.getMetodoPagamento();

        if (metodo == null) {
            throw new IllegalArgumentException(
                    "Selecione uma forma de pagamento.");
        }

        metodo = metodo.trim().toUpperCase(Locale.ROOT);

        if (!metodo.equals("PIX")
                && !metodo.equals("CREDITO")
                && !metodo.equals("DEBITO")) {
            throw new IllegalArgumentException(
                    "Escolha Pix, crédito ou débito.");
        }

        BigDecimal valorTotal = reserva.getValor()
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal valorTaxa = valorTotal.multiply(percentual)
                .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);

        BigDecimal valorRestante = valorTotal.subtract(valorTaxa)
                .setScale(2, RoundingMode.HALF_UP);

        pagamento.setReserva(reserva);
        pagamento.setValorTotal(valorTotal);
        pagamento.setPercentualTaxa(percentual);
        pagamento.setValorTaxa(valorTaxa);
        pagamento.setValorRestante(valorRestante);
        pagamento.setMetodoPagamento(metodo);
        pagamento.setDataCriacao(LocalDateTime.now());

        PagamentoStatus pendente = buscarStatusPagamento("Pendente");
        pagamento.setStatus(pendente);

        Pagamento salvo = pagamentoRepository.save(pagamento);

        registrarLog(salvo, usuario, "Criacao");

        return salvo;
    }

    
        
        @Transactional
        public Pagamento simularResultado(
                Long pagamentoId, Usuario usuario, boolean aprovado) {

        validarUsuario(usuario);

        Pagamento pagamento = pagamentoRepository.findById(pagamentoId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Pagamento não encontrado."));

        Reserva reserva = reservaRepository.buscarPorIdComBloqueio(
        pagamento.getReserva().getId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Reserva não encontrada."));

        validarProprietarioReserva(reserva, usuario);

        // A reserva precisa continuar pendente
        if (reserva.getStatus() == null
                || !"Pendente".equalsIgnoreCase(
                        reserva.getStatus().getDescricao())) {
                throw new IllegalArgumentException(
                        "Só é possível processar pagamentos de reservas pendentes.");
        }

        // A tentativa de pagamento precisa estar pendente
        if (pagamento.getStatus() == null
                || !"Pendente".equalsIgnoreCase(
                        pagamento.getStatus().getDescricao())) {
                throw new IllegalArgumentException(
                        "Somente pagamentos pendentes podem ser processados.");
        }

        // Define o resultado da tentativa de pagamento
        String descricaoPagamento = aprovado ? "Aprovado" : "Recusado";

        PagamentoStatus novoStatus =
                buscarStatusPagamento(descricaoPagamento);

        pagamento.setStatus(novoStatus);

        if (aprovado) {
                // Confirma o pagamento e a reserva
                pagamento.setDataConfirmacao(LocalDateTime.now());

                ReservaStatus confirmada = reservaStatusRepository
                        .findByDescricaoIgnoreCase("Confirmada")
                        .orElseThrow(() -> new IllegalStateException(
                                "Status de reserva Confirmada não cadastrado."));

                reserva.setStatus(confirmada);
                reservaRepository.save(reserva);
        }

        // Salva o resultado da tentativa
        Pagamento atualizado = pagamentoRepository.save(pagamento);

        // Registra a auditoria da tentativa
        registrarLog(
                atualizado,
                usuario,
                aprovado ? "PagamentoAprovado" : "PagamentoRecusado");

        return atualizado;
        }


    @Transactional
    public Reserva confirmarReservaSemTaxa(
            Long reservaId, Usuario usuario) {

        validarUsuario(usuario);

        Reserva reserva = reservaRepository.findById(reservaId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Reserva não encontrada."));

        validarProprietarioReserva(reserva, usuario);

        if (reserva.getQuadra() == null
                || reserva.getQuadra().getArena() == null) {
            throw new IllegalArgumentException(
                    "A reserva precisa estar vinculada a uma arena.");
        }

        BigDecimal percentual =
                reserva.getQuadra().getArena().getPercentualTaxaReserva();

        if (percentual == null
                || percentual.compareTo(BigDecimal.ZERO) != 0) {
            throw new IllegalArgumentException(
                    "Este fluxo só pode ser usado quando a taxa é 0%.");
        }

        ReservaStatus confirmada = reservaStatusRepository
                .findByDescricaoIgnoreCase("Confirmada")
                .orElseThrow(() -> new IllegalStateException(
                        "Status de reserva Confirmada não cadastrado."));

                        reserva.setStatus(confirmada);

                        Reserva reservaSalva = reservaRepository.save(reserva);
                        
                        LogReserva log = new LogReserva();
                        log.setAcao("ConfirmacaoSemTaxa");
                        log.setData_hora(LocalDateTime.now());
                        log.setUsuario(usuario);
                        log.setReserva(reservaSalva);
                        
                        logReservaRepository.save(log);
                        
                        return reservaSalva;
    }

    private PagamentoStatus buscarStatusPagamento(String descricao) {
        return pagamentoStatusRepository
                .findByDescricaoIgnoreCase(descricao)
                .orElseThrow(() -> new IllegalStateException(
                        "Status " + descricao + " não cadastrado."));
    }

    private void validarUsuario(Usuario usuario) {
        if (usuario == null || usuario.getId() == null) {
            throw new IllegalArgumentException(
                    "Informe um usuário válido.");
        }
    }

    private void validarProprietarioReserva(
            Reserva reserva, Usuario usuario) {

        if (reserva.getUsuario() == null
                || reserva.getUsuario().getId() == null
                || !reserva.getUsuario().getId().equals(usuario.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Você não tem permissão para acessar esta reserva.");
        }
    }

    private void registrarLog(
            Pagamento pagamento, Usuario usuario, String acao) {

        LogPagamento log = new LogPagamento();
        log.setAcao(acao);
        log.setData_hora(LocalDateTime.now());
        log.setUsuario(usuario);
        log.setPagamento(pagamento);

        logPagamentoRepository.save(log);
    }
}
