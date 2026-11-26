import { router } from 'expo-router';
import { SafeAreaView } from 'react-native-safe-area-context';
import { useSessao } from '../../App';
import ConfiguracoesScreen from '../screens/ConfiguracoesScreen';
import styles from '../screens/Cliente.styles';

export default function Configuracoes() {
  const { usuario, setUsuario } = useSessao();
  return (
    <SafeAreaView style={styles.fundo} edges={['bottom']}>
      <ConfiguracoesScreen usuario={usuario} onUsuarioAtualizado={setUsuario}
        onVoltar={() => router.dismissTo('/perfil')} />
    </SafeAreaView>
  );
}
