
import { useState } from 'react';
import {
  ActivityIndicator,
  KeyboardAvoidingView,
  Platform,
  Pressable,
  ScrollView,
  Text,
  TextInput,
  View,
} from 'react-native';

import { cpfValido, formatarCpf, login } from '../auth';
import { cores } from '../tema';
import { styles } from './LoginScreen.styles';

export default function LoginScreen({ onLoginSucesso, onIrParaCadastro, aviso }) {
  const [cpf, setCpf] = useState('');
  const [senha, setSenha] = useState('');
  const [mostrarSenha, setMostrarSenha] = useState(false);
  const [erro, setErro] = useState('');
  const [carregando, setCarregando] = useState(false);

  async function fazerLogin() {
    setErro('');

    if (!cpfValido(cpf)) {
      setErro('Informe um CPF válido.');
      return;
    }

    if (!senha) {
      setErro('Informe sua senha.');
      return;
    }

    setCarregando(true);

    try {
      const usuario = await login(cpf, senha);
      onLoginSucesso(usuario);
    } catch (falha) {
      setErro(falha.message);
    } finally {
      setCarregando(false);
    }
  }

  return (
    <KeyboardAvoidingView
      style={styles.tela}
      behavior={Platform.OS === 'ios' ? 'padding' : undefined}
    >
      <ScrollView
        contentContainerStyle={styles.conteudo}
        keyboardShouldPersistTaps="handled"
      >
        <View style={styles.marca}>
          <Text style={styles.logo}>LOCASPORT</Text>
          <View style={styles.linhaVerde} />
          <Text style={styles.subtitulo}>
            RESERVE SUA QUADRA EM SEGUNDOS
          </Text>
        </View>

        <View style={styles.card}>
          <Text style={styles.titulo}>Bem-vindo!</Text>
          <Text style={styles.descricao}>
            Entre com seu CPF e senha.
          </Text>

          <Text style={styles.rotulo}>CPF</Text>
          <TextInput
            style={[styles.input, erro ? styles.inputErro : null]}
            value={cpf}
            onChangeText={(texto) => setCpf(formatarCpf(texto))}
            placeholder="000.000.000-00"
            placeholderTextColor={cores.placeholder}
            keyboardType="number-pad"
            maxLength={14}
            autoComplete="username"
          />

          <Text style={styles.rotulo}>Senha</Text>
          <View>
            <TextInput
              style={[
                styles.input,
                styles.inputSenha,
                erro ? styles.inputErro : null,
              ]}
              value={senha}
              onChangeText={setSenha}
              placeholder="Digite sua senha"
              placeholderTextColor={cores.placeholder}
              secureTextEntry={!mostrarSenha}
              autoCapitalize="none"
              autoComplete="current-password"
              returnKeyType="done"
              onSubmitEditing={fazerLogin}
            />

            <Pressable
              style={styles.botaoMostrar}
              onPress={() => setMostrarSenha(!mostrarSenha)}
            >
              <Text style={styles.textoMostrar}>
                {mostrarSenha ? 'Ocultar' : 'Mostrar'}
              </Text>
            </Pressable>
          </View>

          {!!aviso && <Text style={styles.avisoLogin} accessibilityLiveRegion="polite">{aviso}</Text>}
          {erro ? (
            <Text style={styles.mensagemErro}>{erro}</Text>
          ) : null}

          <Pressable
            style={({ pressed }) => [
              styles.botao,
              pressed && styles.botaoPressionado,
              carregando && styles.botaoDesativado,
            ]}
            onPress={fazerLogin}
            disabled={carregando}
          >
            {carregando ? (
              <ActivityIndicator color={cores.branco} />
            ) : (
              <Text style={styles.textoBotao}>Entrar</Text>
            )}
          </Pressable>

          <View style={styles.areaCadastro}>
            <Text style={styles.textoCadastro}>
              Não tem uma conta?
            </Text>

            <Pressable onPress={onIrParaCadastro}>
              <Text style={styles.linkCadastro}>Cadastre-se</Text>
            </Pressable>
          </View>
        </View>
      </ScrollView>
    </KeyboardAvoidingView>
  );
}
