package com.locasport.LocaSport.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;
import java.util.List;

import com.locasport.LocaSport.model.LogUsuario;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.LogUsuarioRepository;
import com.locasport.LocaSport.repository.UsuarioRepository;

@Service
public class UsuarioService {
    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired 
    private LogUsuarioRepository logUsuarioRepository;

    public List<Usuario> listarTodos() {
        return usuarioRepository.findAll();
    }

    public Usuario buscarporId(Long id) {
        return usuarioRepository.findById(id).orElse(null);
    }

    public Usuario salvar(Usuario usuario, Usuario usuarioOrigem) {
        Usuario usuarioSalvo = usuarioRepository.save(usuario);

        LogUsuario log = new LogUsuario();
        log.setAcao("Criacao");
        log.setData_hora(LocalDateTime.now());
        log.setUsuario(usuarioSalvo);
        log.setUsuarioOrigem(usuarioOrigem);
    
        logUsuarioRepository.save(log);
        return usuarioSalvo;
    }

    public Usuario atualizar(Long id, Usuario usuario, Usuario usuarioOrigem) {
        usuario.setId(id);
        
        Usuario usuarioAtualizado = usuarioRepository.save(usuario);

        LogUsuario log = new LogUsuario();
        log.setAcao("Atualizacao");
        log.setData_hora(LocalDateTime.now());
        log.setUsuario(usuarioAtualizado);
        log.setUsuarioOrigem(usuarioOrigem);

        logUsuarioRepository.save(log);
        return usuarioAtualizado;
    }

     public void excluir(Long id, Usuario usuarioOrigem) {

        Usuario usuario = usuarioRepository.findById(id)
                .orElseThrow();

        LogUsuario log = new LogUsuario();
        log.setAcao("Exclusao");
        log.setData_hora(LocalDateTime.now());
        log.setUsuario(usuario);
        log.setUsuarioOrigem(usuarioOrigem);

        logUsuarioRepository.save(log);

        usuarioRepository.deleteById(id);
    }

    
}