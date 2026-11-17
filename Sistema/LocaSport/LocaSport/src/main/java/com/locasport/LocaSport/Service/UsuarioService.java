
package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.model.LogUsuario;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.model.UsuarioStatus;
import com.locasport.LocaSport.repository.LogUsuarioRepository;
import com.locasport.LocaSport.repository.UsuarioRepository;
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

        if (usuarioOrigem == null) {
            // Cadastro público: sempre Cliente.
            usuario.setPerfil("Cliente");
        } else {
            Usuario origem = buscarAdministradorAutorizado(usuarioOrigem);

            if (!"Administrador".equalsIgnoreCase(origem.getPerfil())) {
                throw new IllegalStateException(
                        "Somente um Administrador pode cadastrar usuários com privilégios administrativos.");
            }

            if (usuario.getPerfil() == null
                    || usuario.getPerfil().isBlank()) {
                usuario.setPerfil("Cliente");
            }
        }

        prepararNovoUsuario(usuario);

        Usuario salvo = usuarioRepository.save(usuario);
        registrarLog(salvo, usuarioOrigem, "Criacao");

        return salvo;
    }

    @Transactional
    public Usuario salvarAdministrador(
            Usuario usuario,
            Usuario usuarioOrigem) {

        Usuario administrador = buscarAdministradorAutorizado(usuarioOrigem);

        if (usuario == null) {
            throw new IllegalArgumentException(
                    "Os dados do usuário são obrigatórios.");
        }

        usuario.setId(null);
        usuario.setCpfIndice(null);
        usuario.setStatus(null);
        usuario.setPerfil("Administrador");

        prepararNovoUsuario(usuario);

        Usuario salvo = usuarioRepository.save(usuario);
        registrarLog(salvo, administrador, "Criacao");

        return salvo;
    }

    @Transactional
    public void criarAdministradorInicial(Usuario usuario) {

        if (usuarioRepository.existsByEmailIgnoreCase(usuario.getEmail())) {
            System.out.println("Administrador inicial já cadastrado.");
            return;
        }

        usuario.setId(null);
        usuario.setCpfIndice(null);
        usuario.setStatus(null);
        usuario.setPerfil("Administrador");

        prepararNovoUsuario(usuario);

        usuarioRepository.save(usuario);

        System.out.println("Administrador inicial criado com sucesso!");
    }

    private Usuario buscarAdministradorAutorizado(Usuario usuarioOrigem) {
        if (usuarioOrigem == null || usuarioOrigem.getId() == null) {
            throw new IllegalStateException(
                    "É necessário um administrador autenticado.");
        }

        Usuario administrador = usuarioRepository
                .findById(usuarioOrigem.getId())
                .orElseThrow(() -> new IllegalStateException(
                        "Usuário autenticado não encontrado."));

        if (administrador.getPerfil() == null
                || !"Administrador".equalsIgnoreCase(
                        administrador.getPerfil())) {
            throw new IllegalStateException(
                    "Somente um Administrador pode executar esta operação.");
        }

        return administrador;
    }

    private String validarCpf(String cpf) {
        if (cpf == null || cpf.isBlank()) {
            throw new IllegalArgumentException("O CPF é obrigatório.");
        }

        cpf = cpf.replaceAll("\\D", "");

        if (cpf.length() != 11) {
            throw new IllegalArgumentException("O CPF deve conter 11 números.");
        }

        if (cpf.matches("(\\d) \\1{10}")) {
            throw new IllegalArgumentException("CPF inválido");
        }

        int soma = 0;

        for (int i = 0; i < 9; i++) {
            soma += Character.getNumericValue(cpf.charAt(i)) * (10 - i);
        }

        int resto = (soma * 10) % 11;
        int primeiroDigito = (resto == 10) ? 0 : resto;

        if (primeiroDigito != Character.getNumericValue(cpf.charAt(9))) {
            throw new IllegalArgumentException("CPF inválido.");
        }

        soma = 0;

        // Calcula o segundo dígito verificador
        for (int i = 0; i < 10; i++) {
            soma += Character.getNumericValue(cpf.charAt(i)) * (11 - i);
        }

        resto = (soma * 10) % 11;
        int segundoDigito = (resto == 10) ? 0 : resto;

        if (segundoDigito != Character.getNumericValue(cpf.charAt(10))) {
            throw new IllegalArgumentException("CPF inválido.");
        }

        return cpf;

    }

    private void validarEmail(String email) {
        if (email == null || email.isBlank()
                || !email.matches("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")) {
            throw new IllegalArgumentException(
                    "Informe um endereço de e-mail válido.");
        }
    }

    private void validarSenha(String senha) {
        if (senha == null || senha.length() < 8) {
            throw new IllegalArgumentException(
                    "A senha deve ter no mínimo 8 caracteres.");
        }

        if (!senha.matches(".*[A-Z].*")) {
            throw new IllegalArgumentException(
                    "A senha deve possuir pelo menos uma letra maiúscula.");
        }

        if (!senha.matches(".*[a-z].*")) {
            throw new IllegalArgumentException(
                    "A senha deve conter pelo menos uma letra minúscula.");
        }

        if (!senha.matches(".*[0-9].*")) {
            throw new IllegalArgumentException(
                    "A senha deve conter pelo menos um número.");
        }

        if (!senha.matches(".*[^a-zA-Z0-9].*")) {
            throw new IllegalArgumentException(
                    "A senha deve conter pelo menos um caractere especial.");
        }
    }

    private void prepararNovoUsuario(Usuario usuario) {
        validarSenha(usuario.getSenha());
        String cpfValidado = validarCpf(usuario.getCpf());
        validarEmail(usuario.getEmail());

        if (usuarioRepository.existsByEmail(usuario.getEmail())) {
            throw new IllegalArgumentException(
                    "Já existe um usuário cadastrado com esse e-mail.");
        }

        usuario.setCpf(cpfValidado);

        String cpfIndice = protecaoDadosService.gerarIndiceCpf(cpfValidado);

        if (usuarioRepository.existsByCpfIndice(cpfIndice)) {
            throw new IllegalArgumentException(
                    "Já existe um usuário cadastrado com esse CPF.");
        }

        usuario.setCpfIndice(cpfIndice);
        usuario.setCpf(
                protecaoDadosService.criptografarCpf(cpfValidado));
        usuario.setSenha(
                protecaoDadosService.hashSenha(usuario.getSenha()));

        UsuarioStatus statusAtivo = usuarioStatusRepository
                .findByDescricaoIgnoreCase("Ativo")
                .orElseThrow(() -> new IllegalStateException(
                        "O status 'Ativo' não está cadastrado no sistema."));

        usuario.setStatus(statusAtivo);
    }

    @Transactional
    public Usuario atualizar(
            Long id,
            Usuario dados,
            Usuario usuarioOrigem) {

        if (dados == null) {
            throw new IllegalArgumentException(
                    "Os dados do usuário são obrigatórios.");
        }

        Usuario existente = usuarioRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Usuário não encontrado."));

        boolean administrador = false;

        if (usuarioOrigem != null && usuarioOrigem.getId() != null) {
            Usuario origem = usuarioRepository
                    .findById(usuarioOrigem.getId())
                    .orElseThrow(() -> new IllegalStateException(
                            "Usuário autenticado não encontrado."));

            administrador = origem.getPerfil() != null
                    && "Administrador".equalsIgnoreCase(origem.getPerfil());

            if (!administrador
                    && !origem.getId().equals(id)) {
                throw new IllegalStateException(
                        "Você só pode atualizar sua própria conta.");
            }
        } else {
            throw new IllegalStateException(
                    "É necessário estar autenticado para atualizar a conta.");
        }

        if (dados.getNome() != null) {
            existente.setNome(dados.getNome());
        }

        if (dados.getEmail() != null) {
            validarEmail(dados.getEmail());

            if (usuarioRepository.existsByEmailAndIdNot(
                    dados.getEmail(), id)) {
                throw new IllegalArgumentException(
                        "Esse e-mail já está cadastrado em outra conta.");
            }

            existente.setEmail(dados.getEmail());
        }

        if (administrador) {
            if (dados.getPerfil() != null) {

                if (!"Cliente".equalsIgnoreCase(dados.getPerfil())
                        && !"Administrador".equalsIgnoreCase(dados.getPerfil())) {
                    throw new IllegalArgumentException(
                            "Perfil inválido. Utilize Cliente ou Administrador.");
                }

                existente.setPerfil(
                        dados.getPerfil().equalsIgnoreCase("Cliente")
                                ? "Cliente"
                                : "Administrador");
            }

            if (dados.getStatus() != null) {
                existente.setStatus(dados.getStatus());
            }
        }

        if (dados.getCpf() != null && !dados.getCpf().isBlank()) {

            String cpfValidado = validarCpf(dados.getCpf());

            String novoIndice = protecaoDadosService
                    .gerarIndiceCpf(cpfValidado);

            Optional<Usuario> usuarioComCpf = usuarioRepository.findByCpfIndice(novoIndice);

            if (usuarioComCpf.isPresent()
                    && !usuarioComCpf.get().getId().equals(id)) {
                throw new IllegalArgumentException(
                        "Esse CPF já está cadastrado em outra conta.");
            }

            existente.setCpfIndice(novoIndice);
            existente.setCpf(
                    protecaoDadosService.criptografarCpf(cpfValidado));
        }

        if (dados.getSenha() != null && !dados.getSenha().isBlank()) {

            validarSenha(dados.getSenha());

            existente.setSenha(
                    protecaoDadosService.hashSenha(dados.getSenha()));
        }

        Usuario atualizado = usuarioRepository.save(existente);
        registrarLog(atualizado, usuarioOrigem, "Atualizacao");

        return atualizado;
    }

    @Transactional
    public void excluir(Long id, Usuario usuarioOrigem) {
        Usuario administrador = buscarAdministradorAutorizado(usuarioOrigem);

        Usuario usuario = usuarioRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Usuário não encontrado."));

        registrarLog(usuario, administrador, "Exclusao");
        usuarioRepository.delete(usuario);
    }

    private void registrarLog(Usuario usuario, Usuario usuarioOrigem, String acao) {
        System.out.println("=== INICIANDO REGISTRO DE LOG ===");

        LogUsuario log = new LogUsuario();
        log.setAcao(acao);
        log.setData_hora(LocalDateTime.now());
        log.setUsuario(usuario);
        log.setUsuarioOrigem(usuarioOrigem);

        if (usuario != null) {
            log.setNomeUsuario(usuario.getNome());
            log.setEmailUsuario(usuario.getEmail());
        }

        LogUsuario salvo = logUsuarioRepository.save(log);

        System.out.println("=== LOG GRAVADO: ID " + salvo.getId() + " ===");
    }
}
