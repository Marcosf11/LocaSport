import { useCallback } from 'react';
import { Text, View } from 'react-native';
import { requisicaoAutenticada } from '../auth';
import { dataBrasileira, useConsulta } from '../cliente';
import { Estado } from './Cliente';
import styles from './Cliente.styles';

export default function AvaliacoesQuadra({ id }) {
  const consultar = useCallback(() => requisicaoAutenticada(`/api/cliente/quadras/${id}/avaliacoes`, 'GET'), [id]);
  const { dados, carregando, erro, carregar } = useConsulta(consultar);
  return <View style={styles.painel}>
    <Text style={styles.titulo}>Avaliações recentes</Text>
    <Estado carregando={carregando} erro={erro} carregar={carregar}
      vazio={!dados.length ? 'Esta quadra ainda não recebeu avaliações.' : ''} />
    {!carregando && !erro && dados.map(item => <View key={item.id}>
      <Text style={styles.avaliacao}>★ {item.nota}/5 · {dataBrasileira(item.data)}</Text>
      {!!item.comentario && <Text style={styles.texto}>{item.comentario}</Text>}
    </View>)}
  </View>;
}
