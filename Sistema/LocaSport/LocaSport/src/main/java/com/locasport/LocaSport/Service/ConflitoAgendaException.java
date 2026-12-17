package com.locasport.LocaSport.Service;

// As consultas de horários já descartam candidatos inválidos via IllegalArgumentException.
public final class ConflitoAgendaException extends IllegalArgumentException {
    public ConflitoAgendaException(String mensagem) {
        super(mensagem);
    }
}
