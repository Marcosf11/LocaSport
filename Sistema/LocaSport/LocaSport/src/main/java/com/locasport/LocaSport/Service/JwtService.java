package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.model.Usuario;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class JwtService {

    private static final long EXPIRACAO_SEGUNDOS = 3600;
    private static final String VERSAO_SESSAO = "versaoSessao";
    private static final String SESSAO_WEB = "sessaoWeb";

    private final JwtEncoder jwtEncoder;

    public JwtService(JwtEncoder jwtEncoder) {
        this.jwtEncoder = jwtEncoder;
    }

    public String gerarToken(Usuario usuario) {
        return gerarToken(usuario, false);
    }

    public String gerarTokenWeb(Usuario usuario) {
        return gerarToken(usuario, true);
    }

    private String gerarToken(Usuario usuario, boolean web) {

        Instant agora = Instant.now();

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("locasport")
                .issuedAt(agora)
                .expiresAt(agora.plusSeconds(EXPIRACAO_SEGUNDOS))
                .subject(usuario.getId().toString())
                .claim("usuarioId", usuario.getId())
                .claim("perfil", usuario.getPerfil())
                .claim(VERSAO_SESSAO, usuario.getVersaoSessao())
                .claim(SESSAO_WEB, web)
                .build();

        JwsHeader header = JwsHeader
                .with(MacAlgorithm.HS256)
                .build();

        return jwtEncoder.encode(
                JwtEncoderParameters.from(header, claims)
        ).getTokenValue();
    }

    public static boolean sessaoWeb(Jwt jwt) {
        return Boolean.TRUE.equals(jwt.getClaims().get(SESSAO_WEB));
    }

    public static boolean sessaoAtual(Jwt jwt, Usuario usuario) {
        Object versao = jwt.getClaims().get(VERSAO_SESSAO);
        if (versao == null) return usuario.getVersaoSessao() == 0;
        return versao instanceof Number numero && numero.longValue() == usuario.getVersaoSessao();
    }

    public long getExpiracaoSegundos() {
        return EXPIRACAO_SEGUNDOS;
    }
}
