
import {
  Image,
  Pressable,
  ScrollView,
  Text,
  View,
} from 'react-native';

import styles from './QuadraScreen.styles';

function formatarPreco(preco) {
  if (preco === null || preco === undefined || preco === '') {
    return 'Preço não informado';
  }

  const valor = Number(preco);

  if (!Number.isFinite(valor)) {
    return 'Preço não informado';
  }

  return `A partir de ${valor.toLocaleString('pt-BR', {
    style: 'currency',
    currency: 'BRL',
  })} / hora`;
}

export default function QuadraScreen({ quadra, onVoltar }) {
  return (
    <View style={styles.tela}>
      <View style={styles.cabecalho}>
        <Pressable onPress={onVoltar} style={styles.botaoVoltar}>
          <Text style={styles.textoVoltar}>‹ Voltar</Text>
        </Pressable>

        <Text style={styles.marca}>LocaSport</Text>
      </View>

      <ScrollView showsVerticalScrollIndicator={false}>
        {quadra.fotoUrl ? (
          <Image
            source={{ uri: quadra.fotoUrl }}
            style={styles.foto}
            resizeMode="cover"
          />
        ) : (
          <View style={styles.fotoSemImagem}>
            <Text style={styles.textoSemImagem}>
              Foto não disponível
            </Text>
          </View>
        )}

        <View style={styles.conteudo}>
          <Text style={styles.nomeQuadra}>
            {quadra.descricao || 'Quadra'}
          </Text>

          <Text style={styles.modalidade}>
            {quadra.modalidade || 'Modalidade não informada'}
          </Text>

          <Text style={styles.preco}>
            {formatarPreco(quadra.preco)}
          </Text>

          <View style={styles.divisor} />

          <Text style={styles.titulo}>Arena</Text>

          <Text style={styles.nomeArena}>
            {quadra.nomeArena || 'Arena não informada'}
          </Text>

          <Text style={styles.endereco}>
            {quadra.enderecoArena || 'Endereço não informado'}
          </Text>

          <View style={styles.divisor} />

          <Text style={styles.titulo}>Faça sua reserva</Text>

          <Text style={styles.descricao}>
            Escolha esta quadra para consultar as datas e os horários
            disponíveis para jogar.
          </Text>

          <View style={styles.botaoIndisponivel}>
            <Text style={styles.textoBotaoIndisponivel}>
              Consulta de horários em implementação
            </Text>
          </View>
        </View>
      </ScrollView>
    </View>
  );
}
