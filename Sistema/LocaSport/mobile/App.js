import { useEffect, useState } from 'react';
import { ActivityIndicator, StyleSheet, View } from 'react-native';
import { StatusBar } from 'expo-status-bar';

import {
  carregarSessao,
  encerrarSessao,
  cadastrarUsuario,
} from './src/auth';

import { cores } from './src/tema';

import LoginScreen from './src/screens/LoginScreen';
import CadastroScreen from './src/screens/CadastroScreen';
import InicioScreen from './src/screens/InicioScreen';

export default function App() {
  const [usuario, setUsuario] = useState(null);
  const [verificando, setVerificando] = useState(true);
  const [tela, setTela] = useState('login');

  useEffect(() => {
    carregarSessao()
      .then((sessao) => {
        setUsuario(sessao);
        setTela('login');
      })
      .catch(() => {
        setUsuario(null);
        setTela('login');
      })
      .finally(() => setVerificando(false));
  }, []);

  async function sair() {
    await encerrarSessao();
    setUsuario(null);
    setTela('login');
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
      ) : tela === 'cadastro' ? (
        <CadastroScreen
          onVoltarLogin={() => setTela('login')}
          onCadastrar={cadastrarUsuario}
        />
      ) : (
        <LoginScreen
          onLoginSucesso={setUsuario}
          onIrParaCadastro={() => setTela('cadastro')}
        />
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