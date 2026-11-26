import { useMemo } from 'react';
import { Linking, View } from 'react-native';
import { API_URL } from '../auth';
import { coordenadasValidas } from '../cliente';
import { Estado } from './Cliente';
import MapaWebView from './MapaWebView';
import { documentoMapa } from './Mapa.documento';
import styles from './InicioScreen.styles';

export default function Mapa({ quadras }) {
  const arenas = new Map(quadras.filter(coordenadasValidas).map(q => [
    q.arenaId, { nome: q.nomeArena, endereco: q.enderecoArena,
      latitude: Number(q.latitude), longitude: Number(q.longitude) },
  ]));
  const dados = JSON.stringify([...arenas.values()]).replace(/</g, '\\u003c');
  const html = useMemo(() => documentoMapa(dados), [dados]);

  if (!arenas.size) return <Estado vazio="Nenhuma arena com localização cadastrada neste resultado." />;
  return <View style={styles.mapa}>
    <MapaWebView html={html} baseUrl={API_URL} abrirLink={url => {
      if (url.startsWith('https://www.openstreetmap.org/')) Linking.openURL(url).catch(() => {});
    }} />
  </View>;
}
