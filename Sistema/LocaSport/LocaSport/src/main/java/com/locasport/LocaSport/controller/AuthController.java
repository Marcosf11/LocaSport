package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.Service.Autorizacao;
import com.locasport.LocaSport.config.HorarioLocaSport;

import com.locasport.LocaSport.Service.JwtService;
import com.locasport.LocaSport.Service.RegistroLog;
import com.locasport.LocaSport.Service.UsuarioService;
import com.locasport.LocaSport.dto.AlterarSenhaRequest;
import com.locasport.LocaSport.Service.ProtecaoDadosService;
import com.locasport.LocaSport.dto.LoginRequest;
import com.locasport.LocaSport.dto.LoginResponse;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.UsuarioRepository;

import org.springframework.http.HttpStatus;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDateTime;
import jakarta.servlet.http.HttpServletRequest;
import com.locasport.LocaSport.config.SecurityConfig;

@RestController
@RequestMapping("/auth")
public class AuthController {

        private final UsuarioRepository usuarioRepository;
        private final ProtecaoDadosService protecaoDadosService;
        private final JwtService jwtService;
        private final UsuarioService usuarioService;
        private static final int LIMITE_TENTATIVAS = 5;
        private static final int TEMPO_BLOQUEIO_MINUTOS = 15;

        public AuthController(
                        UsuarioRepository usuarioRepository,
                        ProtecaoDadosService protecaoDadosService,
                        JwtService jwtService,
                        UsuarioService usuarioService) {
                this.usuarioRepository = usuarioRepository;
                this.protecaoDadosService = protecaoDadosService;
                this.jwtService = jwtService;
                this.usuarioService = usuarioService;
        }

        @PutMapping("/senha")
        public ResponseEntity<ProblemDetail> alterarSenha(
                        @AuthenticationPrincipal Jwt jwt,
                        @RequestBody AlterarSenhaRequest dados) {
                try {
                        usuarioService.alterarSenha(jwt, dados);
                        return ResponseEntity.noContent().build();
                } catch (ResponseStatusException erro) {
                        return ResponseEntity.status(erro.getStatusCode()).body(erro.getBody());
                } catch (IllegalArgumentException erro) {
                        return ResponseEntity.badRequest()
                                .body(ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, erro.getMessage()));
                }
        }

        @PostMapping("/login")
        @Transactional(noRollbackFor = ResponseStatusException.class)
        public LoginResponse login(@RequestBody LoginRequest request) {
                Usuario usuario = autenticar(request);
                if (Autorizacao.global(usuario)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Use o painel web.");
                return new LoginResponse(jwtService.gerarToken(usuario), "Bearer", jwtService.getExpiracaoSegundos(),
                        usuario.getId(), usuario.getNome(), usuario.getPerfil());
        }

        private Usuario autenticar(LoginRequest request) {
                if (request == null
                                || request.cpf() == null
                                || request.cpf().isBlank()
                                || request.senha() == null
                                || request.senha().isBlank()) {
                        throw new ResponseStatusException(
                                        HttpStatus.BAD_REQUEST,
                                        "CPF e senha são obrigatórios.");
                }

                final String indiceCpf;

                try {
                        indiceCpf = protecaoDadosService.gerarIndiceCpf(request.cpf());
                } catch (IllegalArgumentException e) {
                        throw new ResponseStatusException(
                                        HttpStatus.BAD_REQUEST,
                                        "Informe um CPF válido.");
                }

                Usuario usuario = usuarioRepository
                                .buscarPorCpfComBloqueio(indiceCpf)
                                .orElse(null);
                if (usuario == null) {
                        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "CPF ou senha inválidos.");
                }

                LocalDateTime agora = HorarioLocaSport.agoraUtc();
                if (usuario.getBloqueadoAte() != null) {
                        if (usuario.getBloqueadoAte().isAfter(agora)) {
                                throw new ResponseStatusException(HttpStatus.LOCKED,
                                                "Tentativas excedidas. Tente novamente mais tarde.");
                        }
                        eventoBloqueio(usuario, false);
                        usuario.setBloqueadoAte(null);
                        usuario.setTentativasLogin(0);
                        usuarioRepository.save(usuario);
                }

                if (!protecaoDadosService.verificarSenha(
                                request.senha(), usuario.getSenha())) {

                        usuario.setTentativasLogin(usuario.getTentativasLogin() + 1);

                        if (usuario.getTentativasLogin() >= LIMITE_TENTATIVAS) {

                                usuario.setBloqueadoAte(
                                                agora.plusMinutes(TEMPO_BLOQUEIO_MINUTOS));

                                usuarioRepository.save(usuario);
                                eventoBloqueio(usuario, true);

                                throw new ResponseStatusException(
                                                HttpStatus.LOCKED,
                                                "Conta temporariamente bloqueada por excesso de tentativas.");
                        }

                        usuarioRepository.save(usuario);

                        throw new ResponseStatusException(
                                        HttpStatus.UNAUTHORIZED,
                                        "CPF ou senha inválidos.");
                }

                if (usuario.getStatus() == null
                                || !"Ativo".equalsIgnoreCase(
                                                usuario.getStatus().getDescricao())) {
                        throw new ResponseStatusException(
                                        HttpStatus.UNAUTHORIZED,
                                        "CPF ou senha inválidos.");
                }

                usuario.setTentativasLogin(0);
                usuario.setBloqueadoAte(null);
                usuarioRepository.save(usuario);

                return usuario;
        }

        public record SessaoWeb(Long id, String nome, String perfil) {}

        @GetMapping("/csrf")
        public ResponseEntity<java.util.Map<String, String>> csrf(HttpServletRequest request) {
                CsrfToken token = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
                return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                        .body(java.util.Map.of("token", token.getToken()));
        }

        @PostMapping("/web/login")
        @Transactional(noRollbackFor = ResponseStatusException.class)
        public ResponseEntity<SessaoWeb> loginWeb(@RequestBody LoginRequest request) {
                Usuario usuario = autenticar(request);
                if (!Autorizacao.painel(usuario)) {
                        throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                                "O acesso web é exclusivo para administradores.");
                }
                return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                        .header(HttpHeaders.SET_COOKIE, cookieSessao(
                                jwtService.gerarTokenWeb(usuario), jwtService.getExpiracaoSegundos()))
                        .body(new SessaoWeb(usuario.getId(), usuario.getNome(), usuario.getPerfil()));
        }

        @GetMapping("/me")
        public ResponseEntity<SessaoWeb> sessao(@AuthenticationPrincipal Jwt jwt) {
                Usuario usuario = usuarioRepository.findById(Long.valueOf(jwt.getSubject()))
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
                return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                        .body(new SessaoWeb(usuario.getId(), usuario.getNome(), usuario.getPerfil()));
        }

        @PostMapping("/logout")
        @Transactional
        public ResponseEntity<java.util.Map<String, String>> logout(@AuthenticationPrincipal Jwt jwt) {
                Usuario usuario = usuarioRepository.buscarPorIdComBloqueio(Long.valueOf(jwt.getSubject()))
                        .filter(conta -> JwtService.sessaoAtual(jwt, conta))
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
                usuario.revogarSessoes();
                usuarioRepository.save(usuario);
                return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                        .header(HttpHeaders.SET_COOKIE, cookieSessao("", 0))
                        .body(java.util.Map.of("mensagem", "Todas as sessões foram encerradas."));
        }

        private String cookieSessao(String token, long segundos) {
                return ResponseCookie.from(SecurityConfig.COOKIE_SESSAO, token)
                        .httpOnly(true).secure(true).sameSite("Lax").path("/").maxAge(segundos)
                        .build().toString();
        }

        private void eventoBloqueio(Usuario usuario, boolean bloqueado) {
                usuarioService.registrarEvento(usuario, null, RegistroLog.sistema(RegistroLog.SISTEMA),
                                bloqueado ? "BloqueioLogin" : "DesbloqueioLogin",
                                bloqueado ? "Conta bloqueada temporariamente por tentativas de login."
                                        : "Prazo do bloqueio de login encerrado.",
                                bloqueado ? "Liberado" : "Bloqueado", bloqueado ? "Bloqueado" : "Liberado",
                                "Sucesso", RegistroLog.dados("motivo", bloqueado ? "LIMITE_TENTATIVAS" : "PRAZO_ENCERRADO",
                                        "bloqueadoAte", usuario.getBloqueadoAte()));
        }
}
