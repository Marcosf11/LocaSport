import { createContext, useCallback, useEffect, useRef, useState } from 'react';
import { AppState } from 'react-native';
import { requisicaoAutenticada } from './auth';

export const NotificacoesContexto = createContext(null);
export function NotificacoesProvider({ usuarioId, children }) {
  const [consulta, setConsulta] = useState(null);
  const versao = useRef(0);
  const invalidar = useCallback(() => { versao.current++; }, []);
  const carregar = useCallback(async () => {
    if (usuarioId == null) return;
    const pedido = ++versao.current;
    setConsulta(anterior => ({
      usuarioId, dados: anterior?.usuarioId === usuarioId ? anterior.dados : [], carregando: true, erro: '',
    }));
    try {
      const dados = await requisicaoAutenticada('/api/cliente/notificacoes', 'GET');
      if (pedido === versao.current) setConsulta({ usuarioId, dados, carregando: false, erro: '' });
    } catch (falha) {
      if (pedido === versao.current) setConsulta(anterior => ({ ...anterior, carregando: false, erro: falha.message }));
    }
  }, [usuarioId]);

  useEffect(() => {
    if (usuarioId == null) return;
    carregar();
    const assinatura = AppState.addEventListener('change', estado => {
      if (estado === 'active') carregar();
    });
    return () => {
      invalidar();
      assinatura.remove();
    };
  }, [carregar, invalidar, usuarioId]);

  const atual = consulta?.usuarioId === usuarioId ? consulta : null;
  const dados = atual?.dados ?? [];
  const notificacoes = {
    dados, naoLidas: dados.filter(item => item.lida === false).length,
    carregando: atual?.carregando ?? (usuarioId != null), erro: atual?.erro ?? '', carregar,
  };
  return <NotificacoesContexto.Provider value={notificacoes}>{children}</NotificacoesContexto.Provider>;
}

export function dataHoraReserva(valor) {
  return valor ? new Date(valor).toLocaleString('pt-BR', {
    timeZone: 'America/Sao_Paulo', dateStyle: 'short', timeStyle: 'short',
  }) : '—';
}

