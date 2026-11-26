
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

import { listarQuadrasDisponiveis } from '../auth';
import { cores } from '../tema';
import styles from './InicioScreen.styles';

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
      const resultado = await listarQuadrasDisponiveis();

      console.log(
        'DADOS RECEBIDOS DAS QUADRAS:',
        JSON.stringify(resultado, null, 2)
      );

      if (!Array.isArray(resultado)) {
        throw new Error('O servidor retornou uma lista de quadras inválida.');
      }

      setQuadras(resultado);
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
            <Text style={styles.textoEstado}>
              Carregando quadras...
            </Text>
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
              quadras.map((quadra) => (
                <Pressable
                  key={quadra.id}
                  style={styles.cardQuadra}
                  onPress={() => onSelecionarQuadra(quadra)}
                  accessibilityRole="button"
                  accessibilityLabel={`Ver detalhes da quadra ${quadra.descricao || ''}`}
                >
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

                  <View style={styles.informacoesQuadra}>
                    <Text style={styles.nomeQuadra}>
                      {quadra.descricao || 'Quadra'}
                    </Text>

                    <Text style={styles.modalidade}>
                      {quadra.modalidade || 'Modalidade não informada'}
                    </Text>

                    <Text style={styles.preco}>
                      {formatarPreco(quadra.preco)}
                    </Text>

                    <Text style={styles.nomeArena}>
                      {quadra.nomeArena || 'Arena não informada'}
                    </Text>

                    <Text style={styles.enderecoArena}>
                      {quadra.enderecoArena || 'Endereço não informado'}
                    </Text>

                    <Text style={styles.indicacaoToque}>
                      Toque para ver detalhes →
                    </Text>
                  </View>
                </Pressable>
              ))
            )}
          </ScrollView>
        )}
      </View>
    </View>
  );
}
