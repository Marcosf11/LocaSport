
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
import QuadraScreen from './src/screens/QuadraScreen';
import ResumoReservaScreen from './src/screens/ResumoReservaScreen';
import ConfiguracoesScreen from './src/screens/ConfiguracoesScreen';

export default function App() {
  const [usuario, setUsuario] = useState(null);
  const [verificando, setVerificando] = useState(true);
  const [tela, setTela] = useState('login');
  const [quadraSelecionada, setQuadraSelecionada] = useState(null);
  const [dadosReserva, setDadosReserva] = useState(null);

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
    setQuadraSelecionada(null);
    setDadosReserva(null);
    setTela('login');
  }

  function abrirQuadra(quadra) {
    setQuadraSelecionada(quadra);
    setDadosReserva(null);
    setTela('quadra');
  }

  function continuarParaResumo(dados) {
    setDadosReserva(dados);
    setTela('resumoReserva');
  }

  function voltarParaQuadra() {
    setTela('quadra');
  }

  function voltarInicio() {
    setQuadraSelecionada(null);
    setDadosReserva(null);
    setTela('inicio');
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
        tela === 'quadra' && quadraSelecionada ? (
          <QuadraScreen
            quadra={quadraSelecionada}
            onVoltar={voltarInicio}
            onContinuarReserva={continuarParaResumo}
          />
        ) : tela === 'resumoReserva' && dadosReserva ? (
          <ResumoReservaScreen
            dadosReserva={dadosReserva}
            usuario={usuario}
            onVoltar={voltarParaQuadra}
            onVoltarInicio={voltarInicio}
          />
        ) : tela === 'configuracoes' ? (
          <ConfiguracoesScreen
            usuario={usuario}
            onVoltar={voltarInicio}
            onUsuarioAtualizado={setUsuario}
          />
        ) : (
          <InicioScreen
            usuario={usuario}
            onSair={sair}
            onSelecionarQuadra={abrirQuadra}
            onAbrirConfiguracoes={() => setTela('configuracoes')}
          />
        )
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
