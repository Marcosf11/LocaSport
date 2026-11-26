import { useState } from 'react';
import { ScrollView, Text, View } from 'react-native';
import Ionicons from '@expo/vector-icons/Ionicons';
import { router } from 'expo-router';
import { useSessao } from '../../App';
import { cores } from '../tema';
import { Acao, Cabecalho } from './Cliente';
import styles from './Cliente.styles';

export default function PerfilScreen() {
  const { usuario, sair } = useSessao();
  const [saindo, setSaindo] = useState(false);
  const [erro, setErro] = useState('');

  async function encerrar() {
    setSaindo(true);
    setErro('');
    try {
      await sair();
    } catch {
      setErro('Não foi possível encerrar a sessão. Tente novamente.');
      setSaindo(false);
    }
  }

  return <View style={styles.fundo}>
    <Cabecalho titulo="Perfil" />
    <ScrollView contentContainerStyle={styles.conteudo}>
      <View style={styles.painel}>
        <View style={styles.linha}>
          <Ionicons name="person-circle-outline" size={42} color={cores.azulEscuro} />
          <Text style={[styles.titulo, styles.flex]}>{usuario.nome}</Text>
        </View>
        <Acao titulo="Configurações da conta" icone="settings-outline" onPress={() => router.push('/configuracoes')} />
        <Acao titulo={saindo ? 'Saindo…' : 'Sair da conta'} icone="log-out-outline" perigo disabled={saindo} onPress={encerrar} />
        {!!erro && <Text style={styles.erro}>{erro}</Text>}
      </View>
    </ScrollView>
  </View>;
}
