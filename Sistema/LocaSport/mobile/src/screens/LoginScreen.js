import { useState } from 'react';
import {
  ActivityIndicator,
  KeyboardAvoidingView,
  Platform,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import { cpfValido, formatarCpf, login } from '../auth';
import { cores } from '../tema';

export default function LoginScreen({ onLoginSucesso }) {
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
          <Text style={styles.subtitulo}>RESERVE SUA QUADRA EM SEGUNDOS</Text>
        </View>

        <View style={styles.card}>
          <Text style={styles.titulo}>Bem-vindo!</Text>
          <Text style={styles.descricao}>Entre com seu CPF e senha.</Text>

          <Text style={styles.rotulo}>CPF</Text>
          <TextInput
            style={[styles.input, erro ? styles.inputErro : null]}
            value={cpf}
            onChangeText={(texto) => setCpf(formatarCpf(texto))}
            placeholder="000.000.000-00"
            placeholderTextColor={cores.placeholder}
            keyboardType="number-pad"
            autoComplete="username"
            textContentType="username"
            maxLength={14}
            returnKeyType="next"
            accessibilityLabel="CPF"
          />

          <Text style={styles.rotulo}>Senha</Text>
          <View>
            <TextInput
              style={[styles.input, styles.inputSenha, erro ? styles.inputErro : null]}
              value={senha}
              onChangeText={setSenha}
              placeholder="Digite sua senha"
              placeholderTextColor={cores.placeholder}
              secureTextEntry={!mostrarSenha}
              autoCapitalize="none"
              autoComplete="current-password"
              textContentType="password"
              returnKeyType="done"
              onSubmitEditing={fazerLogin}
              accessibilityLabel="Senha"
            />
            <Pressable
              style={styles.botaoMostrar}
              onPress={() => setMostrarSenha((atual) => !atual)}
              accessibilityRole="button"
              accessibilityLabel={mostrarSenha ? 'Ocultar senha' : 'Mostrar senha'}
              hitSlop={8}
            >
              <Text style={styles.textoMostrar}>
                {mostrarSenha ? 'Ocultar' : 'Mostrar'}
              </Text>
            </Pressable>
          </View>

          {erro ? (
            <Text style={styles.mensagemErro} accessibilityRole="alert">
              {erro}
            </Text>
          ) : null}

          <Pressable
            style={({ pressed }) => [
              styles.botao,
              pressed && styles.botaoPressionado,
              carregando && styles.botaoDesativado,
            ]}
            onPress={fazerLogin}
            disabled={carregando}
            accessibilityRole="button"
          >
            {carregando ? (
              <ActivityIndicator color={cores.branco} />
            ) : (
              <Text style={styles.textoBotao}>Entrar</Text>
            )}
          </Pressable>
        </View>
      </ScrollView>
    </KeyboardAvoidingView>
  );
}

const styles = StyleSheet.create({
  tela: {
    flex: 1,
    backgroundColor: cores.azulEscuro,
  },
  conteudo: {
    flexGrow: 1,
    justifyContent: 'center',
    padding: 24,
  },
  marca: {
    marginBottom: 32,
  },
  logo: {
    color: cores.branco,
    fontSize: 32,
    fontWeight: '800',
    letterSpacing: 2,
    marginBottom: 10,
  },
  linhaVerde: {
    width: 56,
    height: 4,
    borderRadius: 2,
    backgroundColor: cores.verde,
    marginBottom: 12,
  },
  subtitulo: {
    color: cores.placeholder,
    fontSize: 12,
    fontWeight: '600',
    letterSpacing: 2,
  },
  card: {
    backgroundColor: cores.branco,
    borderRadius: 16,
    padding: 24,
  },
  titulo: {
    fontSize: 24,
    fontWeight: '700',
    color: cores.texto,
    marginBottom: 4,
  },
  descricao: {
    fontSize: 14,
    color: cores.textoSecundario,
    marginBottom: 24,
  },
  rotulo: {
    fontSize: 13,
    fontWeight: '600',
    color: cores.rotulo,
    marginBottom: 6,
  },
  input: {
    borderWidth: 1,
    borderColor: cores.borda,
    borderRadius: 8,
    paddingHorizontal: 14,
    paddingVertical: 12,
    fontSize: 16,
    color: cores.texto,
    marginBottom: 16,
  },
  inputSenha: {
    paddingRight: 84,
  },
  inputErro: {
    borderColor: '#ef4444',
  },
  botaoMostrar: {
    position: 'absolute',
    right: 12,
    top: 13,
  },
  textoMostrar: {
    color: cores.verdeEscuro,
    fontWeight: '600',
    fontSize: 13,
  },
  mensagemErro: {
    backgroundColor: cores.erroFundo,
    borderWidth: 1,
    borderColor: cores.erroBorda,
    color: cores.erro,
    fontSize: 13,
    padding: 10,
    borderRadius: 8,
    marginBottom: 12,
  },
  botao: {
    backgroundColor: cores.verde,
    borderRadius: 8,
    paddingVertical: 14,
    alignItems: 'center',
    marginTop: 4,
  },
  botaoPressionado: {
    backgroundColor: cores.verdeEscuro,
  },
  botaoDesativado: {
    backgroundColor: cores.verdeClaro,
  },
  textoBotao: {
    color: cores.branco,
    fontSize: 16,
    fontWeight: '600',
  },
});
