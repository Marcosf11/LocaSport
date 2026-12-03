import { useState } from 'react'
import { Image, Pressable, Text, View } from 'react-native'
import Ionicons from '@expo/vector-icons/Ionicons'
import { moeda } from '../cliente'
import { cores } from '../tema'
import styles from './FavoritosConteudo.styles'

const km = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 1 })
const nota = new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 1, maximumFractionDigits: 1 })

export function BotaoRotulo({ titulo, icone, onPress }) {
  return <Pressable accessibilityRole="button" onPress={onPress}
    style={({ pressed }) => [styles.botao, pressed && styles.botaoPressionado]}>
    <Ionicons name={icone} size={18} color={cores.branco} />
    <Text style={styles.botaoTexto}>{titulo}</Text>
  </Pressable>;
}

function Info({ icone, children, cor = '#476371' }) {
  return <View style={styles.info}>
    <Ionicons name={icone} size={15} color={cor} />
    <Text style={styles.infoTexto}>{children}</Text>
  </View>;
}

export default function CatalogoCard({ quadra, distancia, favorito, bloqueado, onAbrir, onFavorito }) {
  const [fotoComErro, setFotoComErro] = useState(null);

  return (
    <Pressable accessible={false} style={styles.card} onPress={onAbrir}>
      <View style={styles.capa}>
        {quadra.fotoUrl && fotoComErro !== quadra.fotoUrl ? (
          <Image source={{ uri: quadra.fotoUrl }} style={styles.imagem} resizeMode="cover"
            onError={() => setFotoComErro(quadra.fotoUrl)} />
        ) : <Ionicons name="football-outline" size={42} color="#318475" />}
        <Pressable accessibilityRole="button" accessibilityLabel={(favorito ? "Remover dos favoritos: " : "Adicionar aos favoritos: ") + quadra.descricao}
          accessibilityState={{ selected: favorito, disabled: bloqueado }} onPress={(event) => {
            event.stopPropagation();
            if (!bloqueado) onFavorito();
          }}
          style={({ pressed }) => [styles.coracao, (pressed || bloqueado) && styles.coracaoInativo]}>
          <Ionicons name={favorito ? "heart" : "heart-outline"} size={23} color={favorito ? cores.erro : cores.azulEscuro} />
        </Pressable>
      </View>
      <View style={styles.dados}>
        <Text style={styles.nome}>{quadra.descricao}</Text>
        {!!quadra.nomeArena && <Text style={styles.arena}>{quadra.nomeArena}</Text>}
        {!!quadra.enderecoArena && <Info icone="location-outline">{quadra.enderecoArena}</Info>}
        <View style={styles.metadados}>
          {!!quadra.modalidade && <Info icone="football-outline">{quadra.modalidade}</Info>}
          {distancia != null && <Info icone="navigate-outline">{km.format(distancia)} km</Info>}
          <Info icone={quadra.notaMedia == null ? 'star-outline' : 'star'} cor="#946200">
            {quadra.notaMedia == null ? 'Sem avaliações' : `${nota.format(quadra.notaMedia)}${quadra.totalAvaliacoes ? ` (${quadra.totalAvaliacoes})` : ''}`}
          </Info>
        </View>
        <View style={styles.rodape}>
          <View style={styles.precoArea}>
            {quadra.preco == null ? <Text style={styles.infoTexto}>Consulte o preço</Text> : (
              <>
                <Text style={styles.infoTexto}>A partir de</Text>
                <Text style={styles.preco}>{moeda.format(quadra.preco)} <Text style={styles.hora}>/ hora</Text></Text>
              </>
            )}
          </View>
          <BotaoRotulo titulo="Ver horários" icone="calendar-outline" onPress={(event) => {
            event.stopPropagation();
            onAbrir();
          }} />
        </View>
      </View>
    </Pressable>
  );
}
