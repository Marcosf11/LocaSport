import { FlatList, Text, useWindowDimensions, View } from 'react-native';
import Ionicons from '@expo/vector-icons/Ionicons';
import { distanciaKm } from '../cliente';
import { CabecalhoInterno, Estado } from './Cliente';
import base from './Cliente.styles';
import styles from './FavoritosConteudo.styles';

import CatalogoCard, { BotaoRotulo } from './CatalogoCard';

export default function FavoritosConteudo({
  quadras, total, localizacao, carregando, erro, erroAoRemover, aviso, bloqueado,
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
            {!!aviso && <Text style={styles.subtitulo} accessibilityLiveRegion="polite">{aviso}</Text>}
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
            <CatalogoCard favorito quadra={item} distancia={distanciaKm(localizacao, item)} bloqueado={bloqueado}
              onAbrir={() => onAbrir(item)} onFavorito={() => onRemover(item.id)} />
          </View>
        )}
      />
    </View>
  );
}
