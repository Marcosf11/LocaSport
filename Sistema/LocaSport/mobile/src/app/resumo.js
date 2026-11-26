import { Redirect, router } from 'expo-router';
import { SafeAreaView } from 'react-native-safe-area-context';
import { useSessao } from '../../App';
import ResumoReservaScreen from '../screens/ResumoReservaScreen';
import styles from '../screens/Cliente.styles';

export default function Resumo() {
  const { usuario, dadosReserva } = useSessao();
  if (!dadosReserva) return <Redirect href="/" />;
  return (
    <SafeAreaView style={styles.fundo} edges={['bottom']}>
      <ResumoReservaScreen dadosReserva={dadosReserva} usuario={usuario}
        onVoltar={() => router.canGoBack() ? router.back() : router.replace('/')}
        onVoltarInicio={() => router.dismissTo('/reservas')} />
    </SafeAreaView>
  );
}
