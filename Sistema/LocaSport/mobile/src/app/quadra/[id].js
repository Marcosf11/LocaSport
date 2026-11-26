import { ActivityIndicator, Text, View } from 'react-native';
import { router, useLocalSearchParams } from 'expo-router';
import { SafeAreaView } from 'react-native-safe-area-context';
import { useSessao } from '../../../App';
import { listarQuadrasDisponiveis } from '../../auth';
import { useConsulta } from '../../cliente';
import QuadraScreen from '../../screens/QuadraScreen';
import { Acao, CabecalhoInterno } from '../../screens/Cliente';
import styles from '../../screens/Cliente.styles';

export default function Quadra() {
  const { id, data, hora } = useLocalSearchParams();
  const { setDadosReserva } = useSessao();
  const { dados, carregando, erro, carregar } = useConsulta(listarQuadrasDisponiveis);
  const quadra = dados.find(item => String(item.id) === id);
  const voltar = () => router.canGoBack() ? router.back() : router.replace('/');

  return (
    <SafeAreaView style={styles.fundo} edges={['bottom']}>
      {quadra ? (
        <QuadraScreen key={quadra.id} quadra={quadra} dataInicial={data} horaInicial={hora}
          onVoltar={voltar} onContinuarReserva={dados => {
            setDadosReserva(dados);
            router.push('/resumo');
          }} />
      ) : (
        <>
          <CabecalhoInterno onVoltar={voltar} />
          <View style={styles.central}>
            {carregando ? <ActivityIndicator /> : <Text style={styles.secundario}>{erro || 'Quadra indisponível.'}</Text>}
            {!!erro && <Acao titulo="Tentar novamente" onPress={carregar} />}
          </View>
        </>
      )}
    </SafeAreaView>
  );
}
