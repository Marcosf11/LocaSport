import Ionicons from '@expo/vector-icons/Ionicons';
import { ActivityIndicator, Pressable, Text, View } from 'react-native';
import { cores } from '../tema';
import styles from './Cliente.styles';

export function Acao({ titulo, icone, onPress, ativo, disabled, destaque, perigo }) {
  return (
    <Pressable accessibilityRole="button" accessibilityState={{ disabled: !!disabled, ...(ativo == null ? {} : { selected: ativo }) }}
      disabled={disabled} onPress={onPress}
      style={[styles.acao, (ativo || destaque) && styles.acaoAtiva, disabled && styles.desabilitado]}>
      {icone && <Ionicons name={icone} size={18} color={perigo ? cores.erro : cores.azulEscuro} />}
      <Text style={[styles.acaoTexto, perigo && styles.erro]}>{titulo}</Text>
    </Pressable>
  );
}

export function Cabecalho({ titulo, descricao, children }) {
  return (
    <View style={styles.cabecalho}>
      <View style={styles.flex}>
        <Text style={styles.tituloBranco}>{titulo}</Text>
        {!!descricao && <Text style={styles.subtituloBranco}>{descricao}</Text>}
      </View>
      {children}
    </View>
  );
}

export function CabecalhoInterno({ onVoltar, children }) {
  return (
    <View style={styles.cabecalhoInterno}>
      <View style={styles.ladoCabecalho}>
        {!!onVoltar && (
          <Pressable accessibilityRole="button" accessibilityLabel="Voltar" onPress={onVoltar}
            android_ripple={{ color: '#ffffff26', borderless: true }}
            style={styles.voltarInterno}>
            <Ionicons name="arrow-back" size={23} color={cores.branco} />
          </Pressable>
        )}
      </View>
      <Text accessibilityRole="header" style={styles.marcaInterna}>
        Loca<Text style={styles.marcaVerde}>Sport</Text>
      </Text>
      <View style={styles.ladoCabecalho}>{children}</View>
    </View>
  );
}

export function Estado({ carregando, erro, vazio, carregar }) {
  if (carregando) return <View style={styles.estado}><ActivityIndicator color={cores.verdeEscuro} /></View>;
  if (!erro && !vazio) return null;
  return (
    <View style={styles.estado}>
      <Text accessibilityLiveRegion="polite" style={erro ? styles.erro : styles.secundario}>{erro || vazio}</Text>
      {!!erro && carregar && <Acao titulo="Tentar novamente" onPress={carregar} />}
    </View>
  );
}
