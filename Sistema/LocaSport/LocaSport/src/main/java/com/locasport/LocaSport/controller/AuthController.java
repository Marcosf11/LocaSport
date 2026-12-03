package com.locasport.LocaSport.controller;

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
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDateTime;

@RestController
@RequestMapping("/auth")
public class AuthController {

        private final UsuarioRepository usuarioRepository;
        private final ProtecaoDadosService protecaoDadosService;
        private final JwtService jwtService;
        private final UsuarioService usuarioService;
        private final java.util.concurrent.atomic.AtomicLong ultimaFalhaSemConta =
                        new java.util.concurrent.atomic.AtomicLong(Long.MIN_VALUE);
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
                        long minuto = java.time.Instant.now().getEpochSecond() / 60;
                        long anterior = ultimaFalhaSemConta.get();
                        if (minuto > anterior && ultimaFalhaSemConta.compareAndSet(anterior, minuto)) {
                                falhaLogin(null, "CONTA_NAO_IDENTIFICADA");
                        }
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
                                falhaLogin(usuario, "CREDENCIAL_INVALIDA");
                                eventoBloqueio(usuario, true);

                                throw new ResponseStatusException(
                                                HttpStatus.LOCKED,
                                                "Conta temporariamente bloqueada por excesso de tentativas.");
                        }

                        usuarioRepository.save(usuario);
                        falhaLogin(usuario, "CREDENCIAL_INVALIDA");

                        throw new ResponseStatusException(
                                        HttpStatus.UNAUTHORIZED,
                                        "CPF ou senha inválidos.");
                }

                if (usuario.getStatus() == null
                                || !"Ativo".equalsIgnoreCase(
                                                usuario.getStatus().getDescricao())) {
                        falhaLogin(usuario, "CONTA_INATIVA");
                        throw new ResponseStatusException(
                                        HttpStatus.UNAUTHORIZED,
                                        "CPF ou senha inválidos.");
                }

                usuario.setTentativasLogin(0);
                usuario.setBloqueadoAte(null);
                usuarioRepository.save(usuario);

                String token = jwtService.gerarToken(usuario);

                usuarioService.registrarEvento(usuario, usuario, RegistroLog.autor(usuario), "LoginSucesso",
                                "Login autenticado.", null, null, "Sucesso", RegistroLog.dados());
                return new LoginResponse(
                                token,
                                "Bearer",
                                jwtService.getExpiracaoSegundos(),
                                usuario.getId(),
                                usuario.getNome(),
                                usuario.getPerfil());
        }
        private void falhaLogin(Usuario usuario, String motivo) {
                usuarioService.registrarEvento(usuario, null, RegistroLog.autor(null), "LoginFalhou",
                                "Tentativa de login recusada.", null, null, "Recusado",
                                RegistroLog.dados("motivo", motivo));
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
