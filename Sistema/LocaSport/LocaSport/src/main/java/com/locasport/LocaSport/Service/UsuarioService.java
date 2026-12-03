
package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.config.HorarioLocaSport;

import com.locasport.LocaSport.dto.AlterarSenhaRequest;
import com.locasport.LocaSport.dto.EnderecoConta;
import com.locasport.LocaSport.dto.MinhaContaRequest;
import com.locasport.LocaSport.dto.MinhaContaResponse;
import com.locasport.LocaSport.model.EnderecoUsuario;
import java.util.Locale;
import com.locasport.LocaSport.model.LogUsuario;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.model.UsuarioStatus;
import com.locasport.LocaSport.repository.LogUsuarioRepository;
import com.locasport.LocaSport.repository.UsuarioRepository;
import com.locasport.LocaSport.repository.UsuarioStatusRepository;

import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
public class UsuarioService {

    private static final int LIMITE_TROCA_SENHA = 5;
    private static final int JANELA_TROCA_SENHA_MINUTOS = 15;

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

        Usuario inicial = usuarioRepository.save(usuario);
        registrarEvento(inicial, null, RegistroLog.sistema(RegistroLog.SISTEMA), "Criacao",
                "Administrador inicial cadastrado.", null, RegistroLog.status(inicial), "Sucesso", RegistroLog.dados());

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

        if (usuarioRepository.existsByEmailIgnoreCase(usuario.getEmail())) {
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

        if (dados.getSenha() != null) {
            throw new IllegalArgumentException("Use a opção Alterar senha para atualizar sua senha.");
        }

        Usuario existente = usuarioRepository.buscarPorIdComBloqueio(id)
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

        var antes = dadosCadastrais(existente);
        var autor = RegistroLog.autor(usuarioOrigem);
        if (dados.getNome() != null) {
            existente.setNome(dados.getNome());
        }

        if (dados.getEmail() != null) {
            validarEmail(dados.getEmail());

            if (usuarioRepository.existsByEmailIgnoreCaseAndIdNot(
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

        Usuario atualizado = usuarioRepository.save(existente);
        registrarAtualizacao(atualizado, usuarioOrigem, autor, antes);

        return atualizado;
    }

    @Transactional
    public MinhaContaResponse atualizarMinhaConta(Jwt jwt, MinhaContaRequest dados) {
        Usuario usuario = buscarContaComBloqueio(jwt);

        var antes = dadosCadastrais(usuario);
        var autor = RegistroLog.autor(usuario);
        if (dados.nome() != null) {
            String nome = dados.nome().strip();
            if (nome.length() < 3 || nome.length() > 255) {
                throw new IllegalArgumentException("Informe um nome de 3 a 255 caracteres.");
            }
            usuario.setNome(nome);
        }

        if (dados.email() != null) {
            String email = dados.email().strip().toLowerCase(Locale.ROOT);
            validarEmail(email);
            if (email.length() > 254) {
                throw new IllegalArgumentException("Informe um e-mail de até 254 caracteres.");
            }
            if (usuarioRepository.existsByEmailIgnoreCaseAndIdNot(email, usuario.getId())) {
                throw new IllegalArgumentException("Esse e-mail já está em uso.");
            }
            usuario.setEmail(email);
        }

        if (dados.telefone() != null) {
            String telefone = dados.telefone().strip();
            String digitos = telefone.replaceAll("\\D", "");
            if (!telefone.isEmpty() && (!telefone.matches("[0-9() -]+")
                    || !digitos.matches("[1-9][0-9](?:[2-5][0-9]{7}|9[0-9]{8})"))) {
                throw new IllegalArgumentException("Informe um telefone brasileiro válido com DDD.");
            }
            usuario.setTelefone(digitos.isEmpty() ? null : digitos);
        }

        if (dados.endereco() != null) {
            usuario.setEnderecoConta(validarEndereco(dados.endereco()));
        }

        usuarioRepository.flush();
        registrarAtualizacao(usuario, usuario, autor, antes);
        return MinhaContaResponse.de(usuario);
    }

    private EnderecoUsuario validarEndereco(EnderecoConta endereco) {
        String cep = campoEndereco(endereco.cep(), 9, "CEP");
        String logradouro = campoEndereco(endereco.logradouro(), 150, "Logradouro");
        String numero = campoEndereco(endereco.numero(), 20, "Número");
        String complemento = campoEndereco(endereco.complemento(), 100, "Complemento");
        String bairro = campoEndereco(endereco.bairro(), 100, "Bairro");
        String cidade = campoEndereco(endereco.cidade(), 100, "Cidade");
        String uf = campoEndereco(endereco.uf(), 2, "UF").toUpperCase(Locale.ROOT);

        if (cep.isEmpty() && logradouro.isEmpty() && numero.isEmpty() && complemento.isEmpty()
                && bairro.isEmpty() && cidade.isEmpty() && uf.isEmpty()) {
            return null;
        }
        if (!cep.matches("[0-9]{5}-?[0-9]{3}") || logradouro.isEmpty() || numero.isEmpty()
                || bairro.isEmpty() || cidade.isEmpty()
                || !uf.matches("AC|AL|AP|AM|BA|CE|DF|ES|GO|MA|MT|MS|MG|PA|PB|PR|PE|PI|RJ|RN|RS|RO|RR|SC|SP|SE|TO")) {
            throw new IllegalArgumentException("Preencha um endereço completo com CEP e UF válidos.");
        }
        return new EnderecoUsuario(cep.replace("-", ""), logradouro, numero, complemento, bairro, cidade, uf);
    }

    private String campoEndereco(String valor, int limite, String campo) {
        String limpo = valor == null ? "" : valor.strip();
        if (limpo.length() > limite || limpo.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Valor inválido para " + campo + ".");
        }
        return limpo;
    }

    private Usuario buscarContaComBloqueio(Jwt jwt) {
        if (jwt == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }

        final Long usuarioId;
        try {
            usuarioId = Long.valueOf(jwt.getSubject());
        } catch (NumberFormatException erro) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }

        Usuario usuario = usuarioRepository.buscarPorIdComBloqueio(usuarioId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        if (!JwtService.sessaoAtual(jwt, usuario) || usuario.getStatus() == null
                || !"Ativo".equalsIgnoreCase(usuario.getStatus().getDescricao())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }

        return usuario;
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public void alterarSenha(Jwt jwt, AlterarSenhaRequest dados) {
        Usuario usuario = buscarContaComBloqueio(jwt);
        if (dados == null || dados.senhaAtual() == null || dados.senhaAtual().isBlank()
                || dados.novaSenha() == null || dados.novaSenha().isBlank()
                || dados.confirmarSenha() == null || dados.confirmarSenha().isBlank()) {
            throw new IllegalArgumentException("Informe a senha atual, a nova senha e a confirmação.");
        }
        if (!dados.novaSenha().equals(dados.confirmarSenha())) {
            throw new IllegalArgumentException("A confirmação não coincide com a nova senha.");
        }
        validarSenha(dados.novaSenha());
        if (excedeLimiteBcrypt(dados.novaSenha())) {
            throw new IllegalArgumentException("A nova senha deve ter até 72 bytes.");
        }

        LocalDateTime agora = HorarioLocaSport.agoraUtc();
        LocalDateTime fimJanela = usuario.getJanelaTrocaSenhaAte();
        boolean janelaAtiva = fimJanela != null && fimJanela.isAfter(agora);
        int tentativas = janelaAtiva ? usuario.getTentativasTrocaSenha() : 0;
        if (tentativas >= LIMITE_TROCA_SENHA) {
            throw limiteTrocaSenha();
        }

        if (excedeLimiteBcrypt(dados.senhaAtual())
                || !protecaoDadosService.verificarSenha(dados.senhaAtual(), usuario.getSenha())) {
            int falhas = tentativas + 1;
            if (!janelaAtiva || falhas == LIMITE_TROCA_SENHA) {
                fimJanela = agora.plusMinutes(JANELA_TROCA_SENHA_MINUTOS);
            }
            usuario.registrarTentativasTrocaSenha(falhas, fimJanela);
            if (falhas == LIMITE_TROCA_SENHA) {
                throw limiteTrocaSenha();
            }
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A senha atual está incorreta.");
        }

        if (dados.senhaAtual().equals(dados.novaSenha())) {
            throw new IllegalArgumentException("A nova senha deve ser diferente da senha atual.");
        }

        usuario.setSenha(protecaoDadosService.hashSenha(dados.novaSenha()));
        usuario.revogarSessoes();
        usuario.registrarTentativasTrocaSenha(0, null);
        registrarLog(usuario, usuario, "AlteracaoSenha");
    }

    private static boolean excedeLimiteBcrypt(String senha) {
        return senha.length() > 72 || senha.getBytes(StandardCharsets.UTF_8).length > 72;
    }

    private static ResponseStatusException limiteTrocaSenha() {
        return new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                "Limite de tentativas atingido. A troca de senha fica bloqueada por 15 minutos.");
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

    private java.util.Map<String, Object> dadosCadastrais(Usuario usuario) {
        var endereco = usuario.getEnderecoConta();
        return RegistroLog.dados("nome", usuario.getNome(), "email", usuario.getEmail(),
                "telefone", usuario.getTelefone(), "cpf", usuario.getCpfIndice(),
                "endereco", endereco == null ? null : java.util.Arrays.asList(endereco.getCep(),
                        endereco.getLogradouro(), endereco.getNumero(), endereco.getComplemento(),
                        endereco.getBairro(), endereco.getCidade(), endereco.getUf()),
                "perfil", usuario.getPerfil(), "status", RegistroLog.status(usuario));
    }

    private void registrarAtualizacao(Usuario usuario, Usuario responsavel, RegistroLog.Autor autor,
            java.util.Map<String, Object> antes) {
        var mudancas = RegistroLog.alteracoes(antes, dadosCadastrais(usuario));
        String anterior = RegistroLog.estado(antes);
        String atual = RegistroLog.status(usuario);
        if (mudancas.containsKey("perfil")) {
            registrarEvento(usuario, responsavel, autor, "AlteracaoPerfil", "Perfil da conta alterado.",
                    anterior, atual, "Sucesso",
                    RegistroLog.dados("perfilAnterior", antes.get("perfil"), "perfilPosterior", usuario.getPerfil()));
        }
        if (mudancas.containsKey("status")) {
            registrarEvento(usuario, responsavel, autor, "AlteracaoStatus", "Status da conta alterado.",
                    anterior, atual, "Sucesso", RegistroLog.dados());
        }
        var campos = mudancas.keySet().stream().filter(c -> !c.equals("perfil") && !c.equals("status")).toList();
        if (!campos.isEmpty()) registrarEvento(usuario, responsavel, autor, "Atualizacao",
                "Dados cadastrais da conta alterados.", anterior, atual, "Sucesso",
                RegistroLog.dados("camposAlterados", campos));
    }

    private void registrarLog(Usuario usuario, Usuario responsavel, String acao) {
        String descricao = switch (acao) {
            case "Criacao" -> "Conta de " + usuario.getPerfil() + " cadastrada.";
            case "Exclusao" -> "Conta excluída.";
            default -> "Senha da conta alterada.";
        };
        registrarEvento(usuario, responsavel, RegistroLog.autor(responsavel), acao, descricao,
                "Criacao".equals(acao) ? null : RegistroLog.status(usuario),
                "Exclusao".equals(acao) ? null : RegistroLog.status(usuario), "Sucesso", RegistroLog.dados());
    }

    public void registrarEvento(Usuario afetado, Usuario responsavel, RegistroLog.Autor autor, String acao,
            String descricao, String anterior, String posterior, String resultado,
            java.util.Map<String, Object> detalhes) {
        LogUsuario log = new LogUsuario();
        log.setAcao(acao);
        log.setData_hora(HorarioLocaSport.agoraUtc());
        log.setUsuarioOrigem(responsavel);
        if (afetado != null) {
            detalhes.put("usuarioAfetadoId", afetado.getId());
            if (!"Exclusao".equals(acao)) log.setUsuario(afetado);
            if (!"LoginFalhou".equals(acao)) log.setNomeUsuario(afetado.getNome());
        }
        RegistroLog.preencher(log, autor, descricao, anterior, posterior, resultado, detalhes);
        logUsuarioRepository.save(log);
    }
}
