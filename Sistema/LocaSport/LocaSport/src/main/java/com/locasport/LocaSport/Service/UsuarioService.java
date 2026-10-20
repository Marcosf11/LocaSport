package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.model.LogUsuario;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.LogUsuarioRepository;
import com.locasport.LocaSport.repository.UsuarioRepository;
import com.locasport.LocaSport.model.UsuarioStatus;
import com.locasport.LocaSport.repository.UsuarioStatusRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
public class UsuarioService {

    private final UsuarioRepository usuarioRepository;
    private final LogUsuarioRepository logUsuarioRepository;
    private final ProtecaoDadosService protecaoDadosService;
    private final UsuarioStatusRepository usuarioStatusRepository;

    public UsuarioService(
            UsuarioRepository usuarioRepository,
            LogUsuarioRepository logUsuarioRepository,
            ProtecaoDadosService protecaoDadosService,
            UsuarioStatusRepository usuarioStatusRepository) {
        this.usuarioRepository = usuarioRepository;
        this.logUsuarioRepository = logUsuarioRepository;
        this.protecaoDadosService = protecaoDadosService;
        this.usuarioStatusRepository = usuarioStatusRepository;
    }

    public List<Usuario> listarTodos() {
        return usuarioRepository.findAll();
    }

    public Usuario buscarporId(Long id) {
        return usuarioRepository.findById(id).orElse(null);
    }

    @Transactional
    public Usuario salvar(Usuario usuario, Usuario usuarioOrigem) {
        if (usuario == null) {
            throw new IllegalArgumentException(
                    "Os dados do usuário são obrigatórios.");
        }

        if (usuario.getSenha() == null || usuario.getSenha().isBlank()) {
            throw new IllegalArgumentException("A senha é obrigatória.");
        }

        String cpfIndice = protecaoDadosService.gerarIndiceCpf(
                usuario.getCpf());

        if (usuarioRepository.existsByCpfIndice(cpfIndice)) {
            throw new IllegalArgumentException(
                    "Já existe um usuário cadastrado com esse CPF.");
        }

        usuario.setCpfIndice(cpfIndice);
        usuario.setCpf(
                protecaoDadosService.criptografarCpf(usuario.getCpf()));
        usuario.setSenha(
                protecaoDadosService.hashSenha(usuario.getSenha()));

        UsuarioStatus statusAtivo = usuarioStatusRepository
                .findByDescricaoIgnoreCase("Ativo")
                .orElseThrow(() -> new IllegalStateException(
                        "O status 'Ativo' não está cadastrado no sistema."));

        usuario.setStatus(statusAtivo);

        if (usuarioOrigem == null) {
            usuario.setPerfil("Cliente");
        }

        Usuario usuarioSalvo = usuarioRepository.save(usuario);

        registrarLog(
                usuarioSalvo, usuarioOrigem, "Criacao");

        return usuarioSalvo;
    }

    @Transactional
    public Usuario atualizar(
            Long id, Usuario dados, Usuario usuarioOrigem) {

        if (dados == null) {
            throw new IllegalArgumentException(
                    "Os dados do usuário são obrigatórios.");
        }

        Usuario existente = usuarioRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Usuário não encontrado."));

        if (dados.getNome() != null) {
            existente.setNome(dados.getNome());
        }

        if (dados.getEmail() != null) {
            existente.setEmail(dados.getEmail());
        }

        if (dados.getPerfil() != null) {
            existente.setPerfil(dados.getPerfil());
        }

        if (dados.getStatus() != null) {
            existente.setStatus(dados.getStatus());
        }

        if (dados.getCpf() != null && !dados.getCpf().isBlank()) {
            String novoIndice = protecaoDadosService.gerarIndiceCpf(
                    dados.getCpf());

            Optional<Usuario> usuarioComCpf = usuarioRepository.findByCpfIndice(novoIndice);

            if (usuarioComCpf.isPresent()
                    && !usuarioComCpf.get().getId().equals(id)) {
                throw new IllegalArgumentException(
                        "Esse CPF já está cadastrado em outra conta.");
            }

            existente.setCpfIndice(novoIndice);
            existente.setCpf(
                    protecaoDadosService.criptografarCpf(dados.getCpf()));
        }

        if (dados.getSenha() != null && !dados.getSenha().isBlank()) {
            existente.setSenha(
                    protecaoDadosService.hashSenha(dados.getSenha()));
        }

        Usuario usuarioAtualizado = usuarioRepository.save(existente);

        registrarLog(
                usuarioAtualizado, usuarioOrigem, "Atualizacao");

        return usuarioAtualizado;
    }

    @Transactional
    public void excluir(Long id, Usuario usuarioOrigem) {

        Usuario usuario = usuarioRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Usuário não encontrado."));

        registrarLog(usuario, usuarioOrigem, "Exclusao");

        usuarioRepository.delete(usuario);
    }

    private void registrarLog(
            Usuario usuario,
            Usuario usuarioOrigem,
            String acao) {

        LogUsuario log = new LogUsuario();
        log.setAcao(acao);
        log.setData_hora(LocalDateTime.now());
        log.setUsuario(usuario);
        log.setUsuarioOrigem(usuarioOrigem);

        logUsuarioRepository.save(log);
    }
}