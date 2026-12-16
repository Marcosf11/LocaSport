package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.repository.UsuarioRepository;
import jakarta.persistence.PessimisticLockException;
import java.util.function.Supplier;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
public class InicializacaoService {
    private final TransactionTemplate transacao;
    private final UsuarioRepository usuarios;

    public InicializacaoService(PlatformTransactionManager manager, UsuarioRepository usuarios) {
        this.usuarios = usuarios;
        transacao = new TransactionTemplate(manager);
        transacao.setIsolationLevel(TransactionDefinition.ISOLATION_SERIALIZABLE);
    }

    // No InnoDB, duas leituras simultâneas de um registro ausente podem
    // conflitar na inserção. Repita toda a transação, incluindo a leitura.
    public <T> T executar(Supplier<T> tarefa) {
        for (int tentativa = 1; ; tentativa++) {
            try {
                return transacao.execute(tx -> tarefa.get());
            } catch (PessimisticLockingFailureException | PessimisticLockException conflito) {
                if (tentativa >= 3) throw conflito;
            }
        }
    }

    public <T> T comoAdministrador(Jwt jwt, Supplier<T> tarefa) {
        if (jwt == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return executar(() -> {
            usuarios.findById(Long.valueOf(jwt.getSubject()))
                    .filter(u -> "Administrador".equalsIgnoreCase(u.getPerfil()))
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
            return tarefa.get();
        });
    }
}
