import { router, useLocalSearchParams } from 'expo-router';
import { SafeAreaView } from 'react-native-safe-area-context';
import { useSessao } from '../../App';
import ConfiguracoesScreen from '../screens/ConfiguracoesScreen';
import styles from '../screens/Cliente.styles';

export default function Configuracoes() {
  const { usuario, setUsuario, sair } = useSessao();
  const { aba } = useLocalSearchParams();
  return (
    <SafeAreaView style={styles.fundo} edges={['bottom']}>
      <ConfiguracoesScreen usuario={usuario} abaInicial={aba} onUsuarioAtualizado={setUsuario}
        onSenhaAlterada={() => sair('senhaAlterada')} onVoltar={() => router.dismissTo('/perfil')} />
    </SafeAreaView>
  );
}
