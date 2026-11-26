import { useEffect } from 'react';
import { AppState } from 'react-native';
import { consultarCheckoutCartao, verificarPagamentoMercadoPago } from './auth';

export function useAcompanharCartao(reservaId, orderId, aoAtualizar) {
  useEffect(() => {
    if (!reservaId || !orderId) return;
    let ativo = true;
    let emCurso = false;

    async function atualizar() {
      if (!ativo || emCurso || AppState.currentState === 'background') return;
      emCurso = true;
      try {
        await verificarPagamentoMercadoPago(orderId).catch(() => {});
        if (!ativo) return;
        const checkout = await consultarCheckoutCartao(reservaId);
        if (ativo) aoAtualizar(checkout);
      } catch {
        // Uma falha pontual é recuperada na consulta seguinte.
      } finally {
        emCurso = false;
      }
    }

    const relogio = setInterval(atualizar, 5000);
    const assinatura = AppState.addEventListener('change', estado => {
      if (estado === 'active') atualizar();
    });
    return () => {
      ativo = false;
      clearInterval(relogio);
      assinatura.remove();
    };
  }, [reservaId, orderId, aoAtualizar]);
}
