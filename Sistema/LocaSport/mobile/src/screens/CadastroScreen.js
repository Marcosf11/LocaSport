
import { useState } from 'react';
import {
  ActivityIndicator,
  Alert,
  KeyboardAvoidingView,
  Platform,
  Pressable,
  ScrollView,
  Text,
  TextInput,
  View,
} from 'react-native';

import { cpfValido, formatarCpf } from '../auth';
import { cores } from '../tema';
import { styles } from './CadastroScreen.styles';

export default function CadastroScreen({ onVoltarLogin, onCadastrar }) {
  const [nome, setNome] = useState('');
  const [cpf, setCpf] = useState('');
  const [email, setEmail] = useState('');
  const [telefone, setTelefone] = useState('');
  const [senha, setSenha] = useState('');
  const [confirmarSenha, setConfirmarSenha] = useState('');
  const [erro, setErro] = useState('');
  const [carregando, setCarregando] = useState(false);

  async function cadastrar() {
    setErro('');

    if (!nome.trim() || !email.trim() || !telefone.trim() ||
        !cpf || !senha || !confirmarSenha) {
      setErro('Preencha todos os campos.');
      return;
    }

    if (!cpfValido(cpf)) {
      setErro('Informe um CPF válido.');
      return;
    }

    if (!email.includes('@') || !email.includes('.')) {
      setErro('Informe um e-mail válido.');
      return;
    }

    if (senha.length < 8) {
      setErro('A senha deve ter pelo menos 8 caracteres.');
      return;
    }

    if (senha !== confirmarSenha) {
      setErro('As senhas não coincidem.');
      return;
    }

    setCarregando(true);

    try {
      await onCadastrar({
        nome,
        cpf,
        telefone,
        email,
        senha,
        confirmarSenha,
      });

      Alert.alert(
        'Cadastro realizado!',
        'Sua conta de cliente foi criada. Agora você pode entrar no aplicativo.',
        [{ text: 'Ir para login', onPress: onVoltarLogin }]
      );
    } catch (falha) {
      setErro(falha.message || 'Não foi possível realizar o cadastro.');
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
          <Text style={styles.subtitulo}>FAÇA SEU CADASTRO</Text>
        </View>

        <View style={styles.card}>
          <Text style={styles.titulo}>Criar conta</Text>
          <Text style={styles.descricao}>
            Preencha seus dados para começar.
          </Text>

          <Text style={styles.rotulo}>Nome completo</Text>
          <TextInput
            style={styles.input}
            value={nome}
            onChangeText={setNome}
            placeholder="Digite seu nome completo"
            placeholderTextColor={cores.placeholder}
            autoCapitalize="words"
          />

          <Text style={styles.rotulo}>CPF</Text>
          <TextInput
            style={styles.input}
            value={cpf}
            onChangeText={(texto) => setCpf(formatarCpf(texto))}
            placeholder="000.000.000-00"
            placeholderTextColor={cores.placeholder}
            keyboardType="number-pad"
            maxLength={14}
          />

          <Text style={styles.rotulo}>E-mail</Text>
          <TextInput
            style={styles.input}
            value={email}
            onChangeText={setEmail}
            placeholder="seuemail@exemplo.com"
            placeholderTextColor={cores.placeholder}
            keyboardType="email-address"
            autoCapitalize="none"
          />

          <Text style={styles.rotulo}>Telefone</Text>
          <TextInput
            style={styles.input}
            value={telefone}
            onChangeText={setTelefone}
            placeholder="(00) 00000-0000"
            placeholderTextColor={cores.placeholder}
            keyboardType="phone-pad"
          />

          <Text style={styles.rotulo}>Senha</Text>
          <TextInput
            style={styles.input}
            value={senha}
            onChangeText={setSenha}
            placeholder="Crie uma senha"
            placeholderTextColor={cores.placeholder}
            secureTextEntry
            autoCapitalize="none"
          />

          <Text style={styles.rotulo}>Confirmar senha</Text>
          <TextInput
            style={styles.input}
            value={confirmarSenha}
            onChangeText={setConfirmarSenha}
            placeholder="Digite a senha novamente"
            placeholderTextColor={cores.placeholder}
            secureTextEntry
            autoCapitalize="none"
          />

          {erro ? (
            <Text style={styles.mensagemErro}>{erro}</Text>
          ) : null}

          <Pressable
            style={({ pressed }) => [
              styles.botao,
              pressed && styles.botaoPressionado,
              carregando && styles.botaoPressionado,
            ]}
            onPress={cadastrar}
            disabled={carregando}
          >
            {carregando ? (
              <ActivityIndicator color={cores.branco} />
            ) : (
              <Text style={styles.textoBotao}>Cadastrar</Text>
            )}
          </Pressable>

          <View style={styles.areaLogin}>
            <Text style={styles.textoLogin}>Já tem uma conta?</Text>
            <Pressable onPress={onVoltarLogin}>
              <Text style={styles.linkLogin}>Entrar</Text>
            </Pressable>
          </View>
        </View>
      </ScrollView>
    </KeyboardAvoidingView>
  );
}
