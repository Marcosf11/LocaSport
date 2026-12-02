import { useEffect, useRef, useState } from 'react';
import { ActivityIndicator, Alert, Platform, Pressable, ScrollView, Text, View } from 'react-native';
import Ionicons from '@expo/vector-icons/Ionicons';
import { router, useIsFocused } from 'expo-router';
import { useSessao } from '../../App';
import { buscarMinhaConta } from '../auth';
import { iniciais } from '../dadosConta';
import { cores } from '../tema';
import { Cabecalho } from './Cliente';
import { styles } from './ConfiguracoesScreen.styles';

const atalhos = [
  ['Dados pessoais', 'Atualize seu nome, e-mail e telefone', 'person-outline', 'dados'],
  ['Segurança', 'Altere a senha da sua conta', 'shield-checkmark-outline', 'seguranca'],
  ['Minhas reservas', 'Consulte suas próximas reservas e seu histórico', 'calendar-outline', '/reservas'],
  ['Meus favoritos', 'Acesse as quadras que você salvou', 'heart-outline', '/favoritos'],
];

function abrirConfiguracoes(aba) {
  router.push({ pathname: '/configuracoes', params: { aba } });
}

export default function PerfilScreen() {
  const { usuario, sair } = useSessao();
  const [conta, setConta] = useState(null);
  const [carregando, setCarregando] = useState(true);
  const [saindo, setSaindo] = useState(false);
  const [erroConta, setErroConta] = useState('');
  const [erroSaida, setErroSaida] = useState('');
  const [tentativa, setTentativa] = useState(0);
  const encerrando = useRef(false);

  const focado = useIsFocused();

  useEffect(() => {
    if (!focado) return;
    let ativo = true;
    buscarMinhaConta().then((resultado) => {
      if (ativo) {
        setConta({ dados: resultado, usuario });
        setErroConta('');
      }
    }).catch((erro) => {
      if (ativo) setErroConta(erro.message);
    }).finally(() => { if (ativo) setCarregando(false); });
    return () => { ativo = false; };
  }, [focado, usuario, tentativa]);

  async function encerrar() {
    if (encerrando.current) return;
    encerrando.current = true;
    setSaindo(true);
    setErroSaida('');
    try {
      await sair();
    } catch {
      setErroSaida('Não foi possível encerrar a sessão. Tente novamente.');
      setSaindo(false);
      encerrando.current = false;
    }
  }

  function confirmarSaida() {
    const mensagem = 'Você precisará entrar novamente para acessar sua conta.';
    if (Platform.OS === 'web') {
      if (window.confirm(mensagem)) encerrar();
      return;
    }
    Alert.alert('Sair da conta?', mensagem, [
      { text: 'Cancelar', style: 'cancel' },
      { text: 'Sair', style: 'destructive', onPress: encerrar },
    ]);
  }

  const { nome, email } = conta?.usuario === usuario ? conta.dados : usuario;
  return <View style={styles.tela}>
    <Cabecalho titulo="Perfil" />
    <ScrollView contentContainerStyle={styles.conteudo}>
      <View style={styles.identidade}>
        <View style={styles.identidadeLinha}>
          <View style={styles.avatar}><Text style={styles.avatarTexto}>{iniciais(nome)}</Text></View>
          <View style={styles.flex}>
            <Text style={styles.nomePerfil} accessibilityRole="header">{nome}</Text>
            {email && <Text style={styles.emailPerfil}>{email}</Text>}
            {carregando && <ActivityIndicator style={styles.indicadorPerfil} color={cores.verdeClaro} accessibilityLabel="Carregando conta" />}
          </View>
        </View>
        <Pressable accessibilityRole="button" style={styles.editar} onPress={() => abrirConfiguracoes('dados')}>
          <Ionicons name="create-outline" size={18} color={cores.verdeClaro} />
          <Text style={styles.editarTexto}>Editar perfil</Text>
        </Pressable>
      </View>

      {!!erroConta && <View style={styles.card}>
        <Text style={styles.avisoErro} accessibilityRole="alert">{erroConta}</Text>
        <Pressable accessibilityRole="button" style={styles.acaoSimples} onPress={() => {
          setCarregando(true);
          setErroConta('');
          setTentativa((valor) => valor + 1);
        }}>
          <Text style={styles.acaoTexto}>Tentar novamente</Text>
        </Pressable>
      </View>}

      <View style={styles.menu}>
        {atalhos.map(([titulo, descricao, icone, destino], indice) => (
          <Pressable key={titulo} accessibilityRole="button" accessibilityHint={descricao}
            style={({ pressed }) => [styles.item, indice > 0 && styles.itemSeparado, pressed && styles.itemPressionado]}
            onPress={() => destino.startsWith('/') ? router.navigate(destino) : abrirConfiguracoes(destino)}>
            <View style={styles.itemIcone}><Ionicons name={icone} size={21} color={cores.azulEscuro} /></View>
            <View style={styles.flex}>
              <Text style={styles.itemTitulo}>{titulo}</Text>
              <Text style={styles.itemDescricao}>{descricao}</Text>
            </View>
            <Ionicons name="chevron-forward" size={18} color={cores.textoSecundario} />
          </Pressable>
        ))}
      </View>

      <Pressable style={styles.sair} accessibilityRole="button" disabled={saindo} onPress={confirmarSaida}>
        {saindo ? <ActivityIndicator color={cores.erro} /> : <Ionicons name="log-out-outline" size={21} color={cores.erro} />}
        <Text style={styles.sairTexto}>{saindo ? 'Saindo…' : 'Sair da conta'}</Text>
      </Pressable>
      {!!erroSaida && <Text style={styles.avisoErro} accessibilityRole="alert">{erroSaida}</Text>}
    </ScrollView>
  </View>;
}
