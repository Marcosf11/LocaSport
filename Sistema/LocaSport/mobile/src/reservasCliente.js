import { useCallback, useState } from 'react';
import { AppState } from 'react-native';
import { useFocusEffect } from 'expo-router';
import { horaCurta, normalizar } from './cliente';

const relogioArena = new Intl.DateTimeFormat('sv-SE', {
  timeZone: 'America/Sao_Paulo', year: 'numeric', month: '2-digit', day: '2-digit',
  hour: '2-digit', minute: '2-digit', second: '2-digit', hourCycle: 'h23',
});
const mesAno = new Intl.DateTimeFormat('pt-BR', { timeZone: 'UTC', month: 'long', year: 'numeric' });

export function agoraNaArena() {
  const partes = Object.fromEntries(relogioArena.formatToParts(new Date()).map(({ type, value }) => [type, value]));
  return `${partes.year}-${partes.month}-${partes.day}T${partes.hour}:${partes.minute}:${partes.second}`;
}

export function useAtualizarReservas(carregar, intervalo) {
  useFocusEffect(useCallback(() => {
    const assinatura = AppState.addEventListener('change', estado => {
      if (estado === 'active') carregar();
    });
    const timer = intervalo && setInterval(() => {
      if (AppState.currentState === 'active') carregar();
    }, intervalo);
    return () => {
      assinatura.remove();
      if (timer) clearInterval(timer);
    };
  }, [carregar, intervalo]));
}

export function useHorarioArena() {
  const [agora, setAgora] = useState(agoraNaArena);
  useFocusEffect(useCallback(() => {
    const atualizar = () => setAgora(agoraNaArena());
    atualizar();
    const timer = setInterval(atualizar, 15000);
    return () => clearInterval(timer);
  }, []));
  return agora;
}

function horaCompleta(hora) {
  if (Array.isArray(hora)) return [hora[0], hora[1], hora[2] ?? 0]
    .map(parte => String(parte).padStart(2, '0')).join(':');
  return hora?.length === 5 ? `${hora}:00` : hora?.slice(0, 8);
}

export function apresentarReserva(reserva, agora) {
  const status = normalizar(reserva.status);
  if (reserva.expiracaoAutomatica) return { aba: 'Histórico', rotulo: 'Expirada' };
  if (status === 'confirmada' && reserva.data && reserva.fim) {
    if (`${reserva.data}T${horaCompleta(reserva.fim)}` > agora) return { aba: 'Próximas', rotulo: 'Confirmada' };
    return { aba: 'Histórico', rotulo: 'Concluída' };
  }
  if (status === 'pendente' || status.startsWith('aguardando ')) {
    return { aba: 'Pendentes', rotulo: status === 'pendente' ? 'Pendente' : reserva.status };
  }
  if (status === 'cancelada') return { aba: 'Histórico', rotulo: 'Cancelada' };
  if (status === 'expirada') return { aba: 'Histórico', rotulo: 'Expirada' };
  if (status === 'concluida') return { aba: 'Histórico', rotulo: 'Concluída' };
  return { aba: 'Histórico', rotulo: reserva.status || 'Status indisponível' };
}

export function horarioReserva(inicio, fim) {
  return inicio && fim ? `${horaCurta(inicio)} – ${horaCurta(fim)}` : 'Horário indisponível';
}

export function lerDataFiltro(texto) {
  if (!texto) return '';
  const partes = /^(\d{2})\/(\d{2})\/(\d{4})$/.exec(texto);
  if (!partes) return null;
  const [, dia, mes, ano] = partes;
  const iso = `${ano}-${mes}-${dia}`;
  const data = new Date(`${iso}T00:00:00Z`);
  return Number.isNaN(data.getTime()) || data.toISOString().slice(0, 10) !== iso ? null : iso;
}

export function agruparPorMes(reservas) {
  const meses = new Map();
  for (const reserva of reservas) {
    const chave = reserva.data?.slice(0, 7) || 'sem-data';
    if (!meses.has(chave)) {
      const data = new Date(`${chave}-01T00:00:00Z`);
      meses.set(chave, {
        key: chave, titulo: Number.isNaN(data.getTime()) ? 'Data indisponível' : mesAno.format(data), data: [],
      });
    }
    meses.get(chave).data.push(reserva);
  }
  return [...meses.values()];
}

export function nomePagamento(forma) {
  const nome = normalizar(forma).replace(/_/g, ' ');
  if (nome === 'pix') return 'Pix';
  if (nome === 'cartao credito' || nome === 'cartao de credito') return 'Cartão de crédito';
  if (nome === 'cartao debito' || nome === 'cartao de debito') return 'Cartão de débito';
  return forma || '';
}
