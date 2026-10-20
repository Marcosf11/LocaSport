
package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.Service.JwtService;
import com.locasport.LocaSport.Service.ProtecaoDadosService;
import com.locasport.LocaSport.dto.LoginRequest;
import com.locasport.LocaSport.dto.LoginResponse;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.UsuarioRepository;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final UsuarioRepository usuarioRepository;
    private final ProtecaoDadosService protecaoDadosService;
    private final JwtService jwtService;

    public AuthController(
            UsuarioRepository usuarioRepository,
            ProtecaoDadosService protecaoDadosService,
            JwtService jwtService) {
        this.usuarioRepository = usuarioRepository;
        this.protecaoDadosService = protecaoDadosService;
        this.jwtService = jwtService;
    }

    @PostMapping("/login")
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
                .findByCpfIndice(indiceCpf)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "CPF ou senha inválidos."));

        if (!protecaoDadosService.verificarSenha(
                request.senha(), usuario.getSenha())) {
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

        String token = jwtService.gerarToken(usuario);

        return new LoginResponse(
                token,
                "Bearer",
                jwtService.getExpiracaoSegundos(),
                usuario.getId(),
                usuario.getNome(),
                usuario.getPerfil());
    }
}
