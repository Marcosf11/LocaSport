import { useEffect, useState } from 'react';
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
import {
  atualizarMinhaConta,
  alterarMinhaSenha,
  atualizarUsuarioSalvo,
  buscarMinhaConta,
  emailValido,
  validarNovaSenha,
} from '../auth';
import { cores } from '../tema';
import { styles } from './ConfiguracoesScreen.styles';

function Aviso({ aviso }) {
  if (!aviso) return null;
  return (
    <Text
      style={aviso.tipo === 'erro' ? styles.avisoErro : styles.avisoSucesso}
      accessibilityRole={aviso.tipo === 'erro' ? 'alert' : 'text'}
    >
      {aviso.texto}
    </Text>
  );
}

function Botao({ titulo, carregando, desativado, onPress }) {
  return (
    <Pressable
      style={({ pressed }) => [
        styles.botao,
        pressed && styles.botaoPressionado,
        (desativado || carregando) && styles.botaoDesativado,
      ]}
      onPress={onPress}
      disabled={desativado || carregando}
      accessibilityRole="button"
    >
      {carregando ? (
        <ActivityIndicator color={cores.branco} />
      ) : (
        <Text style={styles.textoBotao}>{titulo}</Text>
      )}
    </Pressable>
  );
}

export default function ConfiguracoesScreen({ usuario, onVoltar, onUsuarioAtualizado, onSenhaAlterada }) {
  const [nome, setNome] = useState(usuario?.nome || '');
  const [email, setEmail] = useState('');
  const [original, setOriginal] = useState({ nome: usuario?.nome || '', email: '' });
  const [carregando, setCarregando] = useState(true);
  const [salvandoDados, setSalvandoDados] = useState(false);
  const [avisoDados, setAvisoDados] = useState(null);

  const [senhaAtual, setSenhaAtual] = useState('');
  const [novaSenha, setNovaSenha] = useState('');
  const [confirmarSenha, setConfirmarSenha] = useState('');
  const [mostrarSenha, setMostrarSenha] = useState(false);
  const [salvandoSenha, setSalvandoSenha] = useState(false);
  const [avisoSenha, setAvisoSenha] = useState(null);

  useEffect(() => {
    let ativo = true;

    buscarMinhaConta(usuario.id)
      .then((conta) => {
        if (!ativo || !conta) return;
        setNome(conta.nome || '');
        setEmail(conta.email || '');
        setOriginal({ nome: conta.nome || '', email: conta.email || '' });
      })
      .catch((falha) => ativo && setAvisoDados({ tipo: 'erro', texto: falha.message }))
      .finally(() => ativo && setCarregando(false));

    return () => {
      ativo = false;
    };
  }, [usuario.id]);

  const dadosAlterados =
    nome.trim() !== original.nome || email.trim() !== original.email;

  async function salvarDados() {
    setAvisoDados(null);

    const nomeLimpo = nome.trim();
    const emailLimpo = email.trim();

    if (nomeLimpo.length < 3) {
      setAvisoDados({ tipo: 'erro', texto: 'Informe seu nome completo.' });
      return;
    }
    if (!emailValido(emailLimpo)) {
      setAvisoDados({ tipo: 'erro', texto: 'Informe um e-mail válido.' });
      return;
    }

    const alteracoes = {};
    if (nomeLimpo !== original.nome) alteracoes.nome = nomeLimpo;
    if (emailLimpo !== original.email) alteracoes.email = emailLimpo;

    setSalvandoDados(true);
    try {
      const conta = await atualizarMinhaConta(usuario.id, alteracoes);
      const novoNome = conta?.nome || nomeLimpo;
      setOriginal({ nome: novoNome, email: conta?.email || emailLimpo });
      onUsuarioAtualizado?.(await atualizarUsuarioSalvo({ nome: novoNome }));
      setAvisoDados({ tipo: 'sucesso', texto: 'Dados atualizados com sucesso!' });
    } catch (falha) {
      setAvisoDados({ tipo: 'erro', texto: falha.message });
    } finally {
      setSalvandoDados(false);
    }
  }

  async function salvarSenha() {
    setAvisoSenha(null);

    const problema = validarNovaSenha(novaSenha);
    if (problema) {
      setAvisoSenha({ tipo: 'erro', texto: problema });
      return;
    }
    if (novaSenha !== confirmarSenha) {
      setAvisoSenha({ tipo: 'erro', texto: 'A confirmação não é igual à nova senha.' });
      return;
    }

    setSalvandoSenha(true);
    try {
      await alterarMinhaSenha({ senhaAtual, novaSenha, confirmarSenha });
      await onSenhaAlterada();
    } catch (falha) {
      setAvisoSenha({ tipo: 'erro', texto: falha.message });
    } finally {
      setSalvandoSenha(false);
    }
  }

  return (
    <KeyboardAvoidingView
      style={styles.tela}
      behavior={Platform.OS === 'ios' ? 'padding' : undefined}
    >
      <View style={styles.cabecalho}>
        <Pressable
          style={styles.botaoVoltar}
          onPress={onVoltar}
          accessibilityRole="button"
          hitSlop={10}
        >
          <Text style={styles.textoVoltar}>← Voltar</Text>
        </Pressable>
        <Text style={styles.titulo}>Configurações</Text>
        <Text style={styles.subtitulo}>Gerencie os dados da sua conta.</Text>
      </View>

      <ScrollView
        contentContainerStyle={styles.conteudo}
        keyboardShouldPersistTaps="handled"
      >
        <View style={styles.card}>
          <Text style={styles.tituloCard}>Dados pessoais</Text>
          <Text style={styles.descricaoCard}>Nome e e-mail da sua conta.</Text>

          <Text style={styles.rotulo}>Nome completo</Text>
          <TextInput
            style={[styles.input, carregando && styles.inputDesativado]}
            value={nome}
            onChangeText={setNome}
            editable={!carregando}
            autoComplete="name"
            accessibilityLabel="Nome completo"
          />

          <Text style={styles.rotulo}>E-mail</Text>
          <TextInput
            style={[styles.input, carregando && styles.inputDesativado]}
            value={email}
            onChangeText={setEmail}
            editable={!carregando}
            placeholder={carregando ? 'Carregando...' : ''}
            placeholderTextColor={cores.placeholder}
            keyboardType="email-address"
            autoCapitalize="none"
            autoComplete="email"
            accessibilityLabel="E-mail"
          />

          <Aviso aviso={avisoDados} />

          <Botao
            titulo="Salvar alterações"
            carregando={salvandoDados}
            desativado={carregando || !dadosAlterados}
            onPress={salvarDados}
          />
        </View>

        <View style={styles.card}>
          <Text style={styles.tituloCard}>Alterar senha</Text>
          <Text style={styles.descricaoCard}>
            Mínimo de 8 caracteres, com letra maiúscula, minúscula, número e caractere especial.
          </Text>

          <Text style={styles.rotulo}>Senha atual</Text>
          <TextInput
            style={styles.input}
            value={senhaAtual}
            onChangeText={setSenhaAtual}
            secureTextEntry={!mostrarSenha}
            autoCapitalize="none"
            autoComplete="current-password"
            accessibilityLabel="Senha atual"
          />

          <Text style={styles.rotulo}>Nova senha</Text>
          <TextInput
            style={styles.input}
            value={novaSenha}
            onChangeText={setNovaSenha}
            secureTextEntry={!mostrarSenha}
            autoCapitalize="none"
            autoComplete="new-password"
            textContentType="newPassword"
            accessibilityLabel="Nova senha"
          />

          <Text style={styles.rotulo}>Confirmar nova senha</Text>
          <TextInput
            style={styles.input}
            value={confirmarSenha}
            onChangeText={setConfirmarSenha}
            secureTextEntry={!mostrarSenha}
            autoCapitalize="none"
            autoComplete="new-password"
            textContentType="newPassword"
            accessibilityLabel="Confirmar nova senha"
          />

          <Pressable
            style={styles.linhaMostrar}
            onPress={() => setMostrarSenha((atual) => !atual)}
            accessibilityRole="button"
            hitSlop={8}
          >
            <Text style={styles.textoMostrar}>
              {mostrarSenha ? 'Ocultar senhas' : 'Mostrar senhas'}
            </Text>
          </Pressable>

          <Aviso aviso={avisoSenha} />

          <Botao
            titulo="Alterar senha"
            carregando={salvandoSenha}
            desativado={!senhaAtual || !novaSenha || !confirmarSenha}
            onPress={salvarSenha}
          />
        </View>
      </ScrollView>
    </KeyboardAvoidingView>
  );
}
