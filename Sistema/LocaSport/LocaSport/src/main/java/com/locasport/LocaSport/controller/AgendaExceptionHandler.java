package com.locasport.LocaSport.controller;

import com.locasport.LocaSport.Service.ConflitoAgendaException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.HandlerMapping;

@RestControllerAdvice(assignableTypes = {ReservaController.class, TarifaController.class,
        DisponibilidadeController.class})
public class AgendaExceptionHandler {
    private static final String INVALIDO = "Confira os dados informados e tente novamente.";

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<?> validar(MethodArgumentNotValidException erro, HttpServletRequest request) {
        var campo = erro.getBindingResult().getFieldError();
        String detalhe = campo == null ? INVALIDO : switch (campo.getField()) {
            case "quadra", "quadra.id" -> "Informe uma quadra válida.";
            case "inicioFuturo", "data" -> "Informe uma data e hora de início futuras.";
            case "inicio", "fim", "intervaloValido" -> "Informe um horário final posterior ao inicial.";
            case "diaSemana" -> "Informe um dia da semana válido.";
            case "valor" -> "Informe um valor por hora positivo.";
            case "disponivel" -> "Informe se o horário está disponível.";
            case "motivo" -> "Informe o motivo do cancelamento.";
            default -> INVALIDO;
        };
        return resposta(HttpStatus.BAD_REQUEST, detalhe, request);
    }

    @ExceptionHandler({IllegalArgumentException.class, TypeMismatchException.class,
            HttpMessageNotReadableException.class, ConstraintViolationException.class})
    ResponseEntity<?> entradaInvalida(HttpServletRequest request) {
        return resposta(HttpStatus.BAD_REQUEST, INVALIDO, request);
    }

    @ExceptionHandler({ConflitoAgendaException.class, ConcurrencyFailureException.class, DuplicateKeyException.class})
    ResponseEntity<?> conflito(HttpServletRequest request) {
        return resposta(HttpStatus.CONFLICT, "Horário indisponível ou alterado. Atualize a agenda e tente novamente.", request);
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<?> proibido(HttpServletRequest request) {
        return resposta(HttpStatus.FORBIDDEN, "Você não tem permissão para esta operação.", request);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<?> tratar(Exception erro, HttpServletRequest request) {
        HttpStatusCode status = erro instanceof ErrorResponse resposta
                ? resposta.getStatusCode() : HttpStatus.INTERNAL_SERVER_ERROR;
        String detalhe = switch (status.value()) {
            case 400 -> INVALIDO;
            case 401 -> "Autenticação necessária.";
            case 403 -> "Você não tem permissão para esta operação.";
            case 404 -> "Recurso não encontrado.";
            case 409 -> "Conflito com o estado atual. Atualize os dados e tente novamente.";
            default -> "Não foi possível concluir a operação.";
        };
        return resposta(status, detalhe, request);
    }

    private ResponseEntity<?> resposta(HttpStatusCode status, String detalhe, HttpServletRequest request) {
        // O painel lê texto nas operações de faixas. O aplicativo lê o campo detail.
        Object rota = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        String accept = request.getHeader("Accept");
        if (rota != null && rota.toString().contains("/faixas") && (accept == null || accept.equals("*/*"))) {
            return ResponseEntity.status(status).contentType(MediaType.parseMediaType("text/plain;charset=UTF-8"))
                    .body(detalhe);
        }
        return ResponseEntity.status(status).body(ProblemDetail.forStatusAndDetail(status, detalhe));
    }
}
