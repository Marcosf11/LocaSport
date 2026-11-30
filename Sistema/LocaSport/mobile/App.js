import { createContext, useContext, useEffect, useState } from 'react';
import { Stack } from 'expo-router';
import { StatusBar } from 'expo-status-bar';
import { ActivityIndicator, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { carregarSessao, encerrarSessao } from './src/auth';
import { NotificacoesProvider } from './src/notificacoes';
import { cores } from './src/tema';
import styles from './src/screens/Cliente.styles';

const Sessao = createContext(null);
export const useSessao = () => useContext(Sessao);

export default function App() {
  const [usuario, setUsuario] = useState(null);
  const [avisoLogin, setAvisoLogin] = useState('');
  const [carregando, setCarregando] = useState(true);
  const [dadosReserva, setDadosReserva] = useState(null);
  const [localizacao, setLocalizacao] = useState(null);

  useEffect(() => {
    carregarSessao().then(setUsuario).finally(() => setCarregando(false));
  }, []);

  async function sair(motivo) {
    try {
      await encerrarSessao();
    } finally {
      setAvisoLogin(motivo === 'senhaAlterada' ? 'Senha alterada. Entre novamente com a nova senha.' : '');
      setDadosReserva(null);
      setLocalizacao(null);
      setUsuario(null);
    }
  }

  if (carregando) {
    return <View style={styles.central}><ActivityIndicator color={cores.verde} /></View>;
  }

  return (
    <Sessao.Provider value={{ usuario, setUsuario, avisoLogin, setAvisoLogin, sair, dadosReserva, setDadosReserva, localizacao, setLocalizacao }}>
      <NotificacoesProvider usuarioId={usuario?.id}>
        <SafeAreaView style={styles.shell} edges={['top', 'left', 'right']}>
          <StatusBar style="light" />
          <Stack screenOptions={{ headerShown: false, contentStyle: styles.fundo }}>
            <Stack.Protected guard={!!usuario}>
              <Stack.Screen name="(cliente)" />
              <Stack.Screen name="quadra/[id]" />
              <Stack.Screen name="reserva/[id]" />
              <Stack.Screen name="notificacoes" />
              <Stack.Screen name="resumo" />
              <Stack.Screen name="configuracoes" />
            </Stack.Protected>
            <Stack.Protected guard={!usuario}>
              <Stack.Screen name="login" />
              <Stack.Screen name="cadastro" />
            </Stack.Protected>
          </Stack>
        </SafeAreaView>
      </NotificacoesProvider>
    </Sessao.Provider>
  );
}
