
import { useCallback, useEffect, useState } from 'react';
import {
  ActivityIndicator,
  Image,
  Pressable,
  RefreshControl,
  ScrollView,
  Text,
  View,
} from 'react-native';
import * as Location from 'expo-location';

import { listarQuadrasDisponiveis } from '../auth';
import { cores } from '../tema';
import styles from './InicioScreen.styles';

function formatarValor(preco) {
  if (preco === null || preco === undefined || preco === '') {
    return null;
  }

  const valor = Number(preco);

  if (!Number.isFinite(valor)) {
    return null;
  }

  return valor.toLocaleString('pt-BR', {
    style: 'currency',
    currency: 'BRL',
  });
}

async function obterLocalizacaoUsuario() {
  try {
    const permissao = await Location.requestForegroundPermissionsAsync();

    if (permissao.status !== 'granted') {
      return null;
    }

    const localizacao = await Location.getCurrentPositionAsync({
      accuracy: Location.Accuracy.Balanced,
    });

    return {
      latitude: localizacao.coords.latitude,
      longitude: localizacao.coords.longitude,
    };
  } catch (falha) {
    console.warn('Não foi possível obter a localização:', falha);
    return null;
  }
}

function coordenadasValidas(latitude, longitude) {
  if (
    latitude === null ||
    latitude === undefined ||
    longitude === null ||
    longitude === undefined ||
    latitude === '' ||
    longitude === ''
  ) {
    return false;
  }

  const lat = Number(latitude);
  const lon = Number(longitude);

  return (
    Number.isFinite(lat) &&
    Number.isFinite(lon) &&
    lat >= -90 &&
    lat <= 90 &&
    lon >= -180 &&
    lon <= 180
  );
}

function calcularDistanciaKm(origem, destino) {
  const raioTerraKm = 6371;

  const converterParaRadiano = (graus) => (graus * Math.PI) / 180;

  const diferencaLatitude = converterParaRadiano(
    Number(destino.latitude) - origem.latitude
  );

  const diferencaLongitude = converterParaRadiano(
    Number(destino.longitude) - origem.longitude
  );

  const latitudeOrigem = converterParaRadiano(origem.latitude);
  const latitudeDestino = converterParaRadiano(Number(destino.latitude));

  const a =
    Math.sin(diferencaLatitude / 2) ** 2 +
    Math.cos(latitudeOrigem) *
      Math.cos(latitudeDestino) *
      Math.sin(diferencaLongitude / 2) ** 2;

  const c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));

  return raioTerraKm * c;
}

function ordenarQuadrasPorProximidade(quadras, localizacao) {
  if (!localizacao) {
    return quadras;
  }

  return quadras
    .map((quadra, indiceOriginal) => {
      const possuiCoordenadas = coordenadasValidas(
        quadra.latitude,
        quadra.longitude
      );

      return {
        quadra,
        indiceOriginal,
        distancia: possuiCoordenadas
          ? calcularDistanciaKm(localizacao, {
              latitude: quadra.latitude,
              longitude: quadra.longitude,
            })
          : null,
      };
    })
    .sort((a, b) => {
      if (a.distancia === null && b.distancia === null) {
        return a.indiceOriginal - b.indiceOriginal;
      }

      if (a.distancia === null) {
        return 1;
      }

      if (b.distancia === null) {
        return -1;
      }

      return (
        a.distancia - b.distancia ||
        a.indiceOriginal - b.indiceOriginal
      );
    })
    .map((item) => item.quadra);
}

export default function InicioScreen({
  usuario,
  onSair,
  onSelecionarQuadra,
  onAbrirConfiguracoes,
}) {
  const [quadras, setQuadras] = useState([]);
  const [carregando, setCarregando] = useState(true);
  const [atualizando, setAtualizando] = useState(false);
  const [erro, setErro] = useState('');

  const primeiroNome = usuario?.nome?.trim().split(' ')[0] || 'Atleta';

  const carregarQuadras = useCallback(async (atualizacao = false) => {
    if (atualizacao) {
      setAtualizando(true);
    } else {
      setCarregando(true);
    }

    setErro('');

    try {
      const [resultado, localizacao] = await Promise.all([
        listarQuadrasDisponiveis(),
        obterLocalizacaoUsuario(),
      ]);

      if (!Array.isArray(resultado)) {
        throw new Error('O servidor retornou uma lista de quadras inválida.');
      }

      const quadrasOrdenadas = ordenarQuadrasPorProximidade(
        resultado,
        localizacao
      );

      setQuadras(quadrasOrdenadas);
    } catch (falha) {
      console.error('Erro ao carregar quadras:', falha);

      setErro(
        falha.message ||
          'Não foi possível carregar as quadras. Tente novamente.'
      );
    } finally {
      setCarregando(false);
      setAtualizando(false);
    }
  }, []);

  useEffect(() => {
    carregarQuadras();
  }, [carregarQuadras]);

  return (
    <View style={styles.tela}>
      <View style={styles.cabecalho}>
        <View style={styles.identificacao}>
          <Text style={styles.marca}>LocaSport</Text>
          <Text style={styles.saudacao}>Olá, {primeiroNome}!</Text>
          <Text style={styles.subtitulo}>
            Encontre uma quadra para jogar.
          </Text>
        </View>

        <View style={styles.acoesCabecalho}>
          <Pressable
            style={styles.botaoSair}
            onPress={onAbrirConfiguracoes}
            accessibilityRole="button"
            accessibilityLabel="Configurações da conta"
          >
            <Text style={styles.textoSair}>Conta</Text>
          </Pressable>

          <Pressable
            style={styles.botaoSair}
            onPress={onSair}
            accessibilityRole="button"
          >
            <Text style={styles.textoSair}>Sair</Text>
          </Pressable>
        </View>
      </View>

      <View style={styles.conteudo}>
        <Text style={styles.tituloSecao}>Encontre sua quadra</Text>
        <Text style={styles.descricaoSecao}>
          Confira as quadras disponíveis nas arenas.
        </Text>

        {carregando ? (
          <View style={styles.estado}>
            <ActivityIndicator size="large" color={cores.verde} />
            <Text style={styles.textoEstado}>Carregando quadras...</Text>
          </View>
        ) : erro ? (
          <View style={styles.estado}>
            <Text style={styles.textoErro}>{erro}</Text>

            <Pressable
              style={styles.botaoTentarNovamente}
              onPress={() => carregarQuadras()}
              accessibilityRole="button"
            >
              <Text style={styles.textoBotaoTentarNovamente}>
                Tentar novamente
              </Text>
            </Pressable>
          </View>
        ) : (
          <ScrollView
            style={styles.lista}
            contentContainerStyle={styles.listaConteudo}
            showsVerticalScrollIndicator={false}
            refreshControl={
              <RefreshControl
                refreshing={atualizando}
                onRefresh={() => carregarQuadras(true)}
                tintColor={cores.verde}
                colors={[cores.verde]}
              />
            }
          >
            {quadras.length === 0 ? (
              <View style={styles.estadoVazio}>
                <Text style={styles.tituloVazio}>
                  Nenhuma quadra disponível
                </Text>
                <Text style={styles.textoVazio}>
                  No momento, não encontramos quadras ativas para reserva.
                </Text>
              </View>
            ) : (
              quadras.map((quadra) => {
                const valorFormatado = formatarValor(quadra.preco);

                return (
                  <Pressable
                    key={quadra.id}
                    style={({ pressed }) => [
                      styles.cardQuadra,
                      pressed && styles.cardQuadraPressionado,
                    ]}
                    onPress={() => onSelecionarQuadra(quadra)}
                    accessibilityRole="button"
                    accessibilityLabel={`Ver detalhes da quadra ${quadra.descricao || ''}`}
                  >
                    <View style={styles.imagemContainer}>
                      {quadra.fotoUrl ? (
                        <Image
                          source={{ uri: quadra.fotoUrl }}
                          style={styles.fotoQuadra}
                          resizeMode="cover"
                        />
                      ) : (
                        <View style={styles.fotoSemImagem}>
                          <Text style={styles.textoSemImagem}>
                            Foto não disponível
                          </Text>
                        </View>
                      )}

                      <View style={styles.badgeModalidade}>
                        <Text style={styles.textoBadgeModalidade}>
                          {quadra.modalidade || 'Multiesportiva'}
                        </Text>
                      </View>
                    </View>

                    <View style={styles.informacoesQuadra}>
                      <Text style={styles.nomeQuadra} numberOfLines={1}>
                        {quadra.descricao || 'Quadra'}
                      </Text>

                      <View style={styles.blocoLocal}>
                        <Text style={styles.nomeArena} numberOfLines={1}>
                          {quadra.nomeArena || 'Arena não informada'}
                        </Text>
                        <Text style={styles.enderecoArena} numberOfLines={1}>
                          {quadra.enderecoArena || 'Endereço não informado'}
                        </Text>
                      </View>

                      <View style={styles.divisor} />

                      <View style={styles.rodapeCard}>
                        <View style={styles.blocoPreco}>
                          {valorFormatado ? (
                            <>
                              <Text style={styles.labelPreco}>A partir de</Text>
                              <View style={styles.linhaValor}>
                                <Text style={styles.valorPreco}>
                                  {valorFormatado}
                                </Text>
                                <Text style={styles.unidadePreco}> / hora</Text>
                              </View>
                            </>
                          ) : (
                            <Text style={styles.precoNaoInformado}>
                              Preço não informado
                            </Text>
                          )}
                        </View>

                        <View style={styles.botaoDetalhes}>
                          <Text style={styles.textoBotaoDetalhes}>
                            Detalhes →
                          </Text>
                        </View>
                      </View>
                    </View>
                  </Pressable>
                );
              })
            )}
          </ScrollView>
        )}
      </View>
    </View>
  );
}
