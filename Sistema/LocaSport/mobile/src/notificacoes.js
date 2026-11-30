import { createContext } from 'react';
import { requisicaoAutenticada } from './auth';

export const NotificacoesContexto = createContext(null);
export const consultarNotificacoes = () => requisicaoAutenticada('/api/cliente/notificacoes', 'GET');

export function dataHoraReserva(valor) {
  return valor ? new Date(valor).toLocaleString('pt-BR', {
    timeZone: 'America/Sao_Paulo', dateStyle: 'short', timeStyle: 'short',
  }) : '—';
}

