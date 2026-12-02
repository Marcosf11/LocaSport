import { useEffect, useRef, useState } from 'react';
import { usePreventRemove } from 'expo-router';
import Ionicons from '@expo/vector-icons/Ionicons';
import { ActivityIndicator, Alert, KeyboardAvoidingView, Platform, Pressable, ScrollView, Text, TextInput, View } from 'react-native';
import { alterarMinhaSenha, atualizarMinhaConta, atualizarUsuarioSalvo, buscarMinhaConta, emailValido } from '../auth';
import { alteracoesPessoais, dadosPessoais, formatarTelefone, requisitosSenha, senhaDentroDoLimite, telefoneValido } from '../dadosConta';
import { cores } from '../tema';
import { CabecalhoInterno } from './Cliente';
import { styles } from './ConfiguracoesScreen.styles';

const abas = [
  ['dados', 'Dados pessoais', 'person-outline'],
  ['seguranca', 'Segurança', 'shield-checkmark-outline'],
];
const camposDados = [
  ['nome', 'Nome completo', 'name', 'default', 255],
  ['email', 'E-mail', 'email', 'email-address', 254],
  ['telefone', 'Telefone (opcional)', 'tel', 'phone-pad', 15],
];
const camposSenha = [
  ['senhaAtual', 'Senha atual', 'current-password'],
  ['novaSenha', 'Nova senha', 'new-password'],
  ['confirmarSenha', 'Confirmar nova senha', 'new-password'],
];
const senhasVazias = { senhaAtual: '', novaSenha: '', confirmarSenha: '' };

function Aviso({ aviso }) {
  if (!aviso) return null;
  return <Text style={aviso.tipo === 'erro' ? styles.avisoErro : styles.avisoSucesso}
    accessibilityRole={aviso.tipo === 'erro' ? 'alert' : 'text'} accessibilityLiveRegion="polite">{aviso.texto}</Text>;
}

function Botao({ titulo, carregando, desativado, onPress }) {
  const bloqueado = desativado || carregando;
  return <Pressable style={({ pressed }) => [
    styles.botao, pressed && styles.botaoPressionado, bloqueado && styles.botaoDesativado,
  ]} accessibilityRole="button" accessibilityState={{ busy: carregando, disabled: bloqueado }}
  disabled={bloqueado} onPress={onPress}>
    {carregando && <ActivityIndicator color={cores.branco} />}
    <Text style={styles.textoBotao}>{carregando ? 'Salvando…' : titulo}</Text>
  </Pressable>;
}

export default function ConfiguracoesScreen({ usuario, abaInicial, onVoltar, onUsuarioAtualizado, onSenhaAlterada }) {
  const [aba, setAba] = useState(abaInicial === 'seguranca' ? 'seguranca' : 'dados');
  const [dados, setDados] = useState(() => dadosPessoais({}));
  const [original, setOriginal] = useState(null);
  const [senhas, setSenhas] = useState(senhasVazias);
  const [visiveis, setVisiveis] = useState({});
  const [carregando, setCarregando] = useState(true);
  const [tentativa, setTentativa] = useState(0);
  const [salvando, setSalvando] = useState('');
  const [avisos, setAvisos] = useState({});
  const envio = useRef(false);

  useEffect(() => {
    let ativo = true;
    buscarMinhaConta().then((conta) => {
      if (!ativo) return;
      const pessoais = dadosPessoais(conta);
      setDados(pessoais);
      setOriginal(pessoais);
    }).catch((erro) => {
      if (ativo) setAvisos({ conta: { tipo: 'erro', texto: erro.message } });
    }).finally(() => { if (ativo) setCarregando(false); });
    return () => { ativo = false; };
  }, [usuario.id, tentativa]);

  const alteracoes = original ? alteracoesPessoais(dados, original) : {};
  const dadosAlterados = Object.keys(alteracoes).length > 0;
  const nomeValido = dados.nome.trim().length >= 3 && dados.nome.trim().length <= 255;
  const emailCorreto = emailValido(dados.email.trim()) && dados.email.trim().length <= 254;
  const telefoneCorreto = alteracoes.telefone === undefined || telefoneValido(dados.telefone);
  const dadosValidos = nomeValido && emailCorreto && telefoneCorreto;
  const requisitos = requisitosSenha(senhas.novaSenha);
  const senhaAlterada = Object.values(senhas).some(Boolean);
  const senhaNoLimite = senhaDentroDoLimite(senhas.novaSenha);
  const senhaValida = senhas.senhaAtual.trim() && senhaNoLimite && requisitos.every(([, valido]) => valido) &&
    senhas.novaSenha === senhas.confirmarSenha && senhas.senhaAtual !== senhas.novaSenha;

  function confirmarDescarte(acao, mensagem) {
    if (Platform.OS === 'web') {
      if (window.confirm(mensagem)) acao();
      return;
    }
    Alert.alert('Alterações não salvas', mensagem, [
      { text: 'Cancelar', style: 'cancel' },
      { text: 'Descartar', style: 'destructive', onPress: acao },
    ]);
  }

  const desativarProtecao = usePreventRemove(dadosAlterados || senhaAlterada || !!salvando, ({ repeat }) => {
    if (envio.current) return;
    confirmarDescarte(() => {
      if (original) setDados(original);
      setSenhas(senhasVazias);
      repeat();
    }, 'Descartar as alterações e voltar ao perfil?');
  });

  function avisar(secao, tipo, texto) {
    setAvisos((atuais) => ({ ...atuais, [secao]: texto ? { tipo, texto } : null }));
  }

  async function salvarDados() {
    if (envio.current || !dadosAlterados || !dadosValidos) return;
    envio.current = true;
    setSalvando('dados');
    avisar('dados', null, '');
    try {
      const conta = await atualizarMinhaConta(alteracoes);
      const pessoais = dadosPessoais(conta);
      setDados(pessoais);
      setOriginal(pessoais);
      onUsuarioAtualizado({ ...usuario, nome: conta.nome, email: conta.email });
      await atualizarUsuarioSalvo({ nome: conta.nome });
      avisar('dados', 'sucesso', 'Dados pessoais atualizados.');
    } catch (erro) {
      avisar('dados', 'erro', erro.message);
    } finally {
      envio.current = false;
      setSalvando('');
    }
  }

  async function salvarSenha() {
    if (envio.current || !senhaValida) return;
    envio.current = true;
    setSalvando('seguranca');
    avisar('seguranca', null, '');
    try {
      await alterarMinhaSenha(senhas);
      setSenhas(senhasVazias);
      setVisiveis({});
      if (dadosAlterados) setDados(original);
      desativarProtecao();
      await onSenhaAlterada();
    } catch (erro) {
      setSenhas(senhasVazias);
      setVisiveis({});
      avisar('seguranca', 'erro', erro.message);
    } finally {
      envio.current = false;
      setSalvando('');
    }
  }

  function pedirTrocaSenha() {
    if (dadosAlterados) {
      confirmarDescarte(salvarSenha, 'A troca de senha encerra a sessão. Descartar as alterações dos dados pessoais?');
    } else {
      salvarSenha();
    }
  }

  const editavel = !!original && !salvando;
  return <KeyboardAvoidingView style={styles.tela} behavior={Platform.OS === 'ios' ? 'padding' : undefined}>
    <CabecalhoInterno onVoltar={onVoltar} />
    <ScrollView contentContainerStyle={styles.conteudo} keyboardShouldPersistTaps="handled">
      <Text style={styles.titulo} accessibilityRole="header">Configurações</Text>
      <View style={styles.abas} accessibilityRole="tablist">
        {abas.map(([id, titulo, icone]) => (
          <Pressable key={id} accessibilityRole="tab" accessibilityState={{ selected: aba === id }}
            onPress={() => setAba(id)} style={[styles.aba, aba === id && styles.abaAtiva]}>
            <Ionicons name={icone} size={17} color={aba === id ? cores.branco : cores.azulEscuro} />
            <Text style={[styles.abaTexto, aba === id && styles.abaTextoAtiva]}>{titulo}</Text>
          </Pressable>
        ))}
      </View>

      {carregando && <View style={styles.carregando}>
        <ActivityIndicator color={cores.verdeEscuro} /><Text style={styles.descricao}>Carregando conta…</Text>
      </View>}
      {avisos.conta && <View style={styles.card}>
        <Aviso aviso={avisos.conta} />
        <Pressable style={styles.acaoSimples} accessibilityRole="button" onPress={() => {
          setAvisos({}); setCarregando(true); setTentativa((valor) => valor + 1);
        }}><Text style={styles.acaoTexto}>Tentar novamente</Text></Pressable>
      </View>}

      {original && (aba === 'dados' ? <View style={styles.card}>
        <Text style={styles.tituloCard} accessibilityRole="header">Seus dados de contato</Text>
        {camposDados.map(([campo, titulo, complete, teclado, max]) => <View key={campo} style={styles.campo}>
          <Text style={styles.rotulo}>{titulo}</Text>
          <TextInput style={[styles.input, campo === 'telefone' && !telefoneCorreto && styles.inputInvalido]}
            value={dados[campo]} onChangeText={(valor) => {
              setDados({ ...dados, [campo]: campo === 'telefone' ? formatarTelefone(valor) : valor });
              avisar('dados', null, '');
            }} editable={editavel} autoComplete={complete} keyboardType={teclado} maxLength={max}
            autoCapitalize={campo === 'nome' ? 'words' : 'none'} accessibilityLabel={titulo} />
        </View>)}
        {dadosAlterados && !dadosValidos && <Text style={styles.erroCampo}>
          {!nomeValido ? 'Informe um nome de pelo menos 3 caracteres.' :
            !emailCorreto ? 'Informe um e-mail válido.' : 'Informe um telefone brasileiro válido com DDD.'}
        </Text>}
        <Aviso aviso={avisos.dados} />
        <Botao titulo="Salvar alterações" carregando={salvando === 'dados'}
          desativado={!editavel || !dadosAlterados || !dadosValidos} onPress={salvarDados} />
      </View> : <View style={styles.card}>
        <Text style={styles.tituloCard} accessibilityRole="header">Alterar senha</Text>
        <Text style={styles.descricao}>Ao trocar a senha, você precisará entrar novamente.</Text>
        {camposSenha.map(([campo, titulo, complete]) => <View key={campo} style={styles.campo}>
          <Text style={styles.rotulo}>{titulo}</Text>
          <View style={styles.senhaLinha}>
            <TextInput style={[styles.input, styles.inputSenha]} value={senhas[campo]} onChangeText={(valor) => {
              setSenhas({ ...senhas, [campo]: valor }); avisar('seguranca', null, '');
            }} editable={editavel} secureTextEntry={!visiveis[campo]} autoComplete={complete}
              autoCapitalize="none" autoCorrect={false} maxLength={72} accessibilityLabel={titulo} />
            <Pressable style={styles.olho} accessibilityRole="button" disabled={!editavel}
              accessibilityLabel={(visiveis[campo] ? 'Ocultar ' : 'Mostrar ') + titulo.toLowerCase()}
              onPress={() => setVisiveis({ ...visiveis, [campo]: !visiveis[campo] })}>
              <Ionicons name={visiveis[campo] ? 'eye-off-outline' : 'eye-outline'} size={21} color={cores.azulEscuro} />
            </Pressable>
          </View>
        </View>)}
        <View style={styles.requisitos}>
          <Text style={styles.rotulo}>Requisitos da nova senha</Text>
          {requisitos.map(([titulo, valido]) => <View key={titulo} style={styles.requisito} accessible
            accessibilityLabel={titulo + (valido ? ', atendido' : ', pendente')}>
            <Ionicons name={valido ? 'checkmark-circle' : 'ellipse-outline'} size={16}
              color={valido ? cores.verdeEscuro : cores.textoSecundario} />
            <Text style={[styles.requisitoTexto, valido && styles.requisitoAtendido]}>{titulo}</Text>
          </View>)}
        </View>
        {!senhaNoLimite && <Text style={styles.erroCampo}>A nova senha é longa demais.</Text>}
        {!!senhas.confirmarSenha && senhas.novaSenha !== senhas.confirmarSenha &&
          <Text style={styles.erroCampo}>A confirmação deve ser igual à nova senha.</Text>}
        {!!senhas.senhaAtual && senhas.senhaAtual === senhas.novaSenha &&
          <Text style={styles.erroCampo}>A nova senha deve ser diferente da senha atual.</Text>}
        <Aviso aviso={avisos.seguranca} />
        <Botao titulo="Alterar senha" carregando={salvando === 'seguranca'}
          desativado={!editavel || !senhaValida} onPress={pedirTrocaSenha} />
      </View>)}
    </ScrollView>
  </KeyboardAvoidingView>;
}
