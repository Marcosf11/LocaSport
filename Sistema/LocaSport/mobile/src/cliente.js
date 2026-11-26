import { useCallback, useState } from 'react';
import { useFocusEffect } from 'expo-router';

export function useConsulta(consultar, inicial = []) {
  const [dados, setDados] = useState(inicial);
  const [carregando, setCarregando] = useState(true);
  const [falhaConsulta, setFalhaConsulta] = useState(null);
  const [versao, setVersao] = useState(0);
  const carregar = useCallback(() => setVersao(valor => valor + 1), []);

  useFocusEffect(useCallback(() => {
    let ativa = true;
    setCarregando(true);
    setFalhaConsulta(null);
    consultar().then(resultado => {
      if (ativa) setDados(resultado);
    }).catch(falha => {
      if (ativa) setFalhaConsulta({ versao, mensagem: falha.message });
    }).finally(() => {
      if (ativa) setCarregando(false);
    });
    return () => { ativa = false; };
  }, [consultar, versao]));

  const erro = falhaConsulta?.versao === versao ? falhaConsulta.mensagem : '';
  return { dados, setDados, carregando, erro, carregar };
}

export const moeda = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' });

export function coordenadasValidas({ latitude, longitude }) {
  return latitude != null && longitude != null && latitude !== '' && longitude !== ''
    && Math.abs(Number(latitude)) <= 90 && Math.abs(Number(longitude)) <= 180;
}

export function distanciaKm(origem, destino) {
  if (!origem || !coordenadasValidas(destino)) return null;
  const rad = graus => graus * Math.PI / 180;
  const a = Math.sin(rad(destino.latitude - origem.latitude) / 2) ** 2
    + Math.cos(rad(origem.latitude)) * Math.cos(rad(destino.latitude))
    * Math.sin(rad(destino.longitude - origem.longitude) / 2) ** 2;
  return 12742 * Math.asin(Math.sqrt(Math.min(1, a)));
}

export const normalizar = valor => (valor || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase().trim();
export const horaCurta = hora => Array.isArray(hora)
  ? hora.slice(0, 2).map(n => String(n).padStart(2, '0')).join(':')
  : typeof hora === 'string' ? hora.slice(0, 5) : '';
export const dataBrasileira = data => data?.split('-').reverse().join('/');

export function filtrarQuadras(quadras, busca, filtros, ordem, localizacao) {
  const termo = normalizar(busca);
  return quadras
    .map(quadra => ({ ...quadra, distancia: distanciaKm(localizacao, quadra) }))
    .filter(q => (
      (normalizar(q.descricao).includes(termo) || normalizar(q.nomeArena).includes(termo))
      && (!filtros.modalidade || normalizar(q.modalidade) === filtros.modalidade)
      && (!filtros.preco || (q.preco != null && Number(q.preco) <= Number(filtros.preco)))
      && (!filtros.distancia || !localizacao || (q.distancia != null && q.distancia <= Number(filtros.distancia)))
    ))
    .sort((a, b) => {
      if (ordem === 'Preço') return (a.preco ?? Infinity) - (b.preco ?? Infinity);
      if (ordem === 'Avaliação') return (b.notaMedia ?? -1) - (a.notaMedia ?? -1);
      return (a.distancia ?? Infinity) - (b.distancia ?? Infinity);
    });
}
