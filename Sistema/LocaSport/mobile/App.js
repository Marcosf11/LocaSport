import { useEffect, useState } from 'react';
import { ActivityIndicator, StyleSheet, View } from 'react-native';
import { StatusBar } from 'expo-status-bar';
import { carregarSessao, encerrarSessao } from './src/auth';
import { cores } from './src/tema';
import LoginScreen from './src/screens/LoginScreen';
import InicioScreen from './src/screens/InicioScreen';

export default function App() {
  const [usuario, setUsuario] = useState(null);
  const [verificando, setVerificando] = useState(true);

  // Ao abrir o app, recupera a sessão salva (se ainda for válida).
  useEffect(() => {
    carregarSessao()
      .then(setUsuario)
      .finally(() => setVerificando(false));
  }, []);

  async function sair() {
    await encerrarSessao();
    setUsuario(null);
  }

  if (verificando) {
    return (
      <View style={styles.carregando}>
        <ActivityIndicator size="large" color={cores.verde} />
      </View>
    );
  }

  return (
    <>
      <StatusBar style="light" />
      {usuario ? (
        <InicioScreen usuario={usuario} onSair={sair} />
      ) : (
        <LoginScreen onLoginSucesso={setUsuario} />
      )}
    </>
  );
}

const styles = StyleSheet.create({
  carregando: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: cores.azulEscuro,
  },
});
