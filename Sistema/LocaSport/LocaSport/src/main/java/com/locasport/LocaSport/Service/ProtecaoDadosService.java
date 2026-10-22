package com.locasport.LocaSport.Service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

@Service
public class ProtecaoDadosService {

    private static final int TAMANHO_IV = 12;
    private static final int TAMANHO_TAG = 128;

    private final SecureRandom random = new SecureRandom();
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    @Value("${CPF_ENCRYPTION_KEY:}")
    private String chaveCriptografia;

    @Value("${CPF_HMAC_KEY:}")
    private String chaveIndice;

    public String criptografarCpf(String cpf) {
        String normalizado = normalizarCpf(cpf);

        try {
            byte[] iv = new byte[TAMANHO_IV];
            random.nextBytes(iv);

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(
                    Cipher.ENCRYPT_MODE,
                    new SecretKeySpec(obterChave(chaveCriptografia), "AES"),
                    new GCMParameterSpec(TAMANHO_TAG, iv));

            byte[] cifrado = cipher.doFinal(
                    normalizado.getBytes(StandardCharsets.UTF_8));

            byte[] resultado = new byte[iv.length + cifrado.length];
            System.arraycopy(iv, 0, resultado, 0, iv.length);
            System.arraycopy(
                    cifrado, 0, resultado, iv.length, cifrado.length);

            return "v1:" + Base64.getEncoder().encodeToString(resultado);

        } catch (Exception e) {
            throw new IllegalStateException(
                    "Não foi possível proteger o CPF.", e);
        }
    }

    public String descriptografarCpf(String cpfCriptografado) {
        if (cpfCriptografado == null
                || !cpfCriptografado.startsWith("v1:")) {
            throw new IllegalArgumentException(
                    "CPF criptografado inválido.");
        }

        try {
            byte[] dados = Base64.getDecoder().decode(
                    cpfCriptografado.substring(3));

            if (dados.length <= TAMANHO_IV) {
                throw new IllegalArgumentException(
                        "Dados criptografados inválidos.");
            }

            byte[] iv = Arrays.copyOfRange(dados, 0, TAMANHO_IV);
            byte[] cifrado = Arrays.copyOfRange(
                    dados, TAMANHO_IV, dados.length);

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(
                    Cipher.DECRYPT_MODE,
                    new SecretKeySpec(obterChave(chaveCriptografia), "AES"),
                    new GCMParameterSpec(TAMANHO_TAG, iv));

            return new String(
                    cipher.doFinal(cifrado),
                    StandardCharsets.UTF_8);

        } catch (Exception e) {
            throw new IllegalStateException(
                    "Não foi possível recuperar o CPF.", e);
        }
    }

    public String gerarIndiceCpf(String cpf) {
        String normalizado = normalizarCpf(cpf);

        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(
                    obterChave(chaveIndice), "HmacSHA256"));

            byte[] hash = mac.doFinal(
                    normalizado.getBytes(StandardCharsets.UTF_8));

            StringBuilder resultado = new StringBuilder();

            for (byte b : hash) {
                resultado.append(String.format("%02x", b & 0xff));
            }

            return resultado.toString();

        } catch (Exception e) {
            e.printStackTrace();
            throw new IllegalStateException(
                    "Não foi possível gerar o índice do CPF.", e);
        }
    }

    public String hashSenha(String senha) {
        if (senha == null || senha.isBlank()) {
            throw new IllegalArgumentException(
                    "A senha é obrigatória.");
        }

        return passwordEncoder.encode(senha);
    }

    public boolean verificarSenha(String senha, String hash) {
        return senha != null
                && hash != null
                && !hash.isBlank()
                && passwordEncoder.matches(senha, hash);
    }

    private String normalizarCpf(String cpf) {
        if (cpf == null || cpf.isBlank()) {
            throw new IllegalArgumentException("O CPF é obrigatório.");
        }

        String normalizado = cpf.replaceAll("\\D", "");

        if (!normalizado.matches("\\d{11}")) {
            throw new IllegalArgumentException(
                    "O CPF deve conter 11 dígitos.");
        }

        return normalizado;
    }

    private byte[] obterChave(String chaveBase64) {
        if (chaveBase64 == null || chaveBase64.isBlank()) {
            throw new IllegalStateException(
                    "As chaves de proteção do CPF não estão configuradas.");
        }

        byte[] chave;

        try {
            chave = Base64.getDecoder().decode(chaveBase64);
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException(
                    "Chave inválida: esperado valor Base64.", e);
        }

        if (chave.length != 32) {
            throw new IllegalStateException(
                    "A chave deve ter exatamente 32 bytes.");
        }

        return chave;
    }
}