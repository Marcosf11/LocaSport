import { useState } from 'react';
import { FlatList, Image, Pressable, Text, useWindowDimensions, View } from 'react-native';
import Ionicons from '@expo/vector-icons/Ionicons';
import { distanciaKm, moeda } from '../cliente';
import { cores } from '../tema';
import { CabecalhoInterno, Estado } from './Cliente';
import base from './Cliente.styles';
import styles from './FavoritosConteudo.styles';

const km = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 1 });
const nota = new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 1, maximumFractionDigits: 1 });

export default function FavoritosConteudo({
  quadras, total, localizacao, carregando, erro, erroAoRemover, bloqueado,
  recarregar, onAbrir, onRemover, onExplorar,
}) {
  const { width, fontScale } = useWindowDimensions();
  const colunas = width >= 720 && fontScale < 1.5 ? 2 : 1;

  return (
    <View style={base.fundo}>
      <CabecalhoInterno />
      <FlatList
        key={colunas}
        numColumns={colunas}
        columnWrapperStyle={colunas > 1 ? styles.linha : undefined}
        contentContainerStyle={styles.conteudo}
        data={erro ? [] : quadras}
        keyExtractor={item => String(item.id)}
        onRefresh={recarregar}
        refreshing={carregando && quadras.length > 0}
        ListHeaderComponent={
          <View style={styles.intro}>
            <View style={styles.tituloLinha}>
              <Text accessibilityRole="header" style={styles.titulo}>Meus favoritos</Text>
              {total != null && (
                <View style={styles.contagem}>
                  <Ionicons name="heart" size={15} color="#07664b" />
                  <Text accessibilityLabel={`${total} ${total === 1 ? 'quadra favorita' : 'quadras favoritas'}`}
                    style={styles.contagemTexto}>{total}</Text>
                </View>
              )}
            </View>
            <Text style={styles.subtitulo}>Suas quadras preferidas em um só lugar</Text>
            {!carregando && !erro && quadras.length > 0 && total > quadras.length && (
              <Text style={styles.subtitulo}>Algumas quadras salvas estão indisponíveis.</Text>
            )}
            {!!erroAoRemover && <Estado erro={erroAoRemover} />}
          </View>
        }
        ListEmptyComponent={carregando || erro ? (
          <Estado carregando={carregando && !erro} erro={erro} carregar={recarregar} />
        ) : (
          <View style={styles.vazio}>
            <View style={styles.iconeVazio}><Ionicons name="heart-outline" size={30} color="#07664b" /></View>
            <Text style={styles.tituloVazio}>{total ? 'Favoritos indisponíveis' : 'Nenhuma quadra favorita'}</Text>
            <Text style={styles.textoVazio}>
              {total ? 'Explore outras quadras enquanto suas favoritas estão indisponíveis.'
                : 'Toque no coração de uma quadra para encontrá-la aqui depois.'}
            </Text>
            <BotaoRotulo titulo="Explorar quadras" icone="compass-outline" onPress={onExplorar} />
          </View>
        )}
        renderItem={({ item }) => (
          <View style={colunas > 1 ? styles.celula : styles.celulaUnica}>
            <FavoritoCard quadra={item} distancia={distanciaKm(localizacao, item)} bloqueado={bloqueado}
              onAbrir={() => onAbrir(item)} onRemover={() => onRemover(item.id)} />
          </View>
        )}
      />
    </View>
  );
}

function BotaoRotulo({ titulo, icone, onPress }) {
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

function FavoritoCard({ quadra, distancia, bloqueado, onAbrir, onRemover }) {
  const [fotoComErro, setFotoComErro] = useState(null);

  return (
    <View style={styles.card}>
      <View style={styles.capa}>
        {quadra.fotoUrl && fotoComErro !== quadra.fotoUrl ? (
          <Image source={{ uri: quadra.fotoUrl }} style={styles.imagem} resizeMode="cover"
            onError={() => setFotoComErro(quadra.fotoUrl)} />
        ) : <Ionicons name="football-outline" size={42} color="#318475" />}
        <Pressable accessibilityRole="button" accessibilityLabel={`Remover ${quadra.descricao} dos favoritos`}
          accessibilityState={{ selected: true, disabled: bloqueado }} disabled={bloqueado} onPress={onRemover}
          style={({ pressed }) => [styles.coracao, (pressed || bloqueado) && styles.coracaoInativo]}>
          <Ionicons name="heart" size={23} color="#b91c4d" />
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
          <BotaoRotulo titulo="Ver horários" icone="calendar-outline" onPress={onAbrir} />
        </View>
      </View>
    </View>
  );
}
