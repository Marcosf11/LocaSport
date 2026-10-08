package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.model.LogPagamento;
import com.locasport.LocaSport.model.Pagamento;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.LogPagamentoRepository;
import com.locasport.LocaSport.repository.PagamentoRepository;

import java.time.LocalDateTime;

import org.springframework.stereotype.Service;

@Service
public class PagamentoService {

    private final PagamentoRepository pagamentoRepository;
    private final LogPagamentoRepository logPagamentoRepository;

    public PagamentoService(
            PagamentoRepository pagamentoRepository,
            LogPagamentoRepository logPagamentoRepository) {

        this.pagamentoRepository = pagamentoRepository;
        this.logPagamentoRepository = logPagamentoRepository;
    }

    public Pagamento salvar(Pagamento pagamento, Usuario usuario) {
        Pagamento pagamentoSalvo = pagamentoRepository.save(pagamento);

        LogPagamento log = new LogPagamento();
        log.setAcao("Criacao");
        log.setData_hora(LocalDateTime.now());
        log.setUsuario(usuario);
        log.setPagamento(pagamentoSalvo);

        logPagamentoRepository.save(log);

        return pagamentoSalvo;
    }
}