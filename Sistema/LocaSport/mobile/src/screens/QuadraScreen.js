
import { useEffect, useState } from 'react';

import {
  ActivityIndicator,
  Image,
  Pressable,
  ScrollView,
  Text,
  View,
} from 'react-native';

import {
  consultarHorariosDisponiveis,
} from '../auth';

import { horaCurta } from '../cliente';
import AvaliacoesQuadra from './AvaliacoesQuadra';
import styles from './QuadraScreen.styles';

const DURACOES = [1, 2, 3, 4];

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

function dataLocalISO(data) {
  const ano = data.getFullYear();
  const mes = String(data.getMonth() + 1).padStart(2, '0');
  const dia = String(data.getDate()).padStart(2, '0');

  return `${ano}-${mes}-${dia}`;
}

function formatarData(data) {
  return data.toLocaleDateString('pt-BR', {
    weekday: 'long',
    day: '2-digit',
    month: 'long',
    year: 'numeric',
  });
}

function calcularHorarioFinal(horarioInicial, duracaoHoras) {
  const [hora, minuto] = horarioInicial.split(':').map(Number);

  const totalMinutos = hora * 60 + minuto + duracaoHoras * 60;

  const horaFinal = Math.floor(totalMinutos / 60) % 24;
  const minutoFinal = totalMinutos % 60;

  return `${String(horaFinal).padStart(2, '0')}:${String(minutoFinal).padStart(2, '0')}:00`;
}

export default function QuadraScreen({
  quadra,
  dataInicial,
  horaInicial,
  onVoltar,
  onContinuarReserva,
}) {
  const [dataSelecionada, setDataSelecionada] = useState(() => {
    const hoje = new Date();
    hoje.setHours(0, 0, 0, 0);
    const inicial = typeof dataInicial === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(dataInicial)
      ? new Date(dataInicial + 'T00:00:00') : null;
    return inicial && inicial >= hoje && dataLocalISO(inicial) === dataInicial ? inicial : hoje;
  });

  const [duracaoHoras, setDuracaoHoras] = useState(1);
  const [horarios, setHorarios] = useState([]);
  const [horarioSelecionado, setHorarioSelecionado] = useState(null);
  const [carregando, setCarregando] = useState(false);
  const [erro, setErro] = useState('');
  const [tentativa, setTentativa] = useState(0);

  const quadraId = quadra?.id ?? quadra?.quadraId;

  const dataConsulta = dataLocalISO(dataSelecionada);

  useEffect(() => {
    let ativo = true;

    async function carregarHorarios() {
      setCarregando(true);
      setErro('');
      setHorarios([]);
      setHorarioSelecionado(null);

      try {
        const resultado = await consultarHorariosDisponiveis(
          quadraId,
          dataConsulta,
          duracaoHoras
        );

        if (!ativo) {
          return;
        }

        const disponiveis = resultado.map(horaCurta).filter(Boolean);
        setHorarios(disponiveis);
        if (dataConsulta === dataInicial && duracaoHoras === 1 && disponiveis.includes(horaInicial)) {
          setHorarioSelecionado(horaInicial);
        }
      } catch (falha) {
        if (ativo) {
          setErro(falha.message || 'Não foi possível consultar os horários.');
        }
      } finally {
        if (ativo) {
          setCarregando(false);
        }
      }
    }

    carregarHorarios();

    return () => {
      ativo = false;
    };
  }, [quadraId, dataConsulta, duracaoHoras, dataInicial, horaInicial, tentativa]);

  function alterarData(dias) {
    setDataSelecionada((atual) => {
      const novaData = new Date(atual);
      novaData.setDate(novaData.getDate() + dias);
      return novaData;
    });
  }

  function voltarParaHoje() {
    const hoje = new Date();
    hoje.setHours(0, 0, 0, 0);
    setDataSelecionada(hoje);
  }

  function continuarParaResumo() {
    if (!horarioSelecionado || !quadraId) {
      return;
    }

    const horarioFinal = calcularHorarioFinal(
      horarioSelecionado,
      duracaoHoras
    );

    const dadosReserva = {
      quadra: {
        id: quadraId,
      },
      data: dataConsulta,
      Hora_Inicio: `${horarioSelecionado}:00`,
      Hora_Fim: horarioFinal,
    };

    onContinuarReserva({
      quadra,
      data: dataConsulta,
      duracaoHoras,
      horarioInicial: horarioSelecionado,
      horarioFinal,
      reserva: dadosReserva,
    });
  }

  const hoje = new Date();
  hoje.setHours(0, 0, 0, 0);

  const ehHoje = dataSelecionada.getTime() === hoje.getTime();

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
            Escolha uma data e a duração da partida para consultar os
            horários disponíveis nesta quadra.
          </Text>

          <Text style={styles.subtitulo}>Data da reserva</Text>

          <View style={styles.navegacaoData}>
            <Pressable
              style={styles.botaoData}
              onPress={() => alterarData(-1)}
              disabled={ehHoje}
            >
              <Text
                style={[
                  styles.textoBotaoData,
                  ehHoje && styles.textoDesabilitado,
                ]}
              >
                ‹
              </Text>
            </Pressable>

            <View style={styles.dataCentral}>
              <Text style={styles.textoData}>
                {formatarData(dataSelecionada)}
              </Text>

              {!ehHoje && (
                <Pressable onPress={voltarParaHoje}>
                  <Text style={styles.linkHoje}>Voltar para hoje</Text>
                </Pressable>
              )}
            </View>

            <Pressable
              style={styles.botaoData}
              onPress={() => alterarData(1)}
            >
              <Text style={styles.textoBotaoData}>›</Text>
            </Pressable>
          </View>

          <Text style={styles.subtitulo}>Duração da partida</Text>

          <View style={styles.opcoesDuracao}>
            {DURACOES.map((duracao) => {
              const selecionada = duracaoHoras === duracao;

              return (
                <Pressable
                  key={duracao}
                  style={[
                    styles.opcaoDuracao,
                    selecionada && styles.opcaoDuracaoSelecionada,
                  ]}
                  onPress={() => setDuracaoHoras(duracao)}
                >
                  <Text
                    style={[
                      styles.textoDuracao,
                      selecionada && styles.textoDuracaoSelecionada,
                    ]}
                  >
                    {duracao} {duracao === 1 ? 'hora' : 'horas'}
                  </Text>
                </Pressable>
              );
            })}
          </View>

          <Text style={styles.subtitulo}>Horários disponíveis</Text>

          {carregando ? (
            <View style={styles.estadoConsulta}>
              <ActivityIndicator size="large" color="#16834A" />
              <Text style={styles.textoEstado}>
                Consultando horários...
              </Text>
            </View>
          ) : erro ? (
            <View style={styles.mensagemErro}>
              <Text style={styles.textoErro}>{erro}</Text>

              <Pressable
                style={styles.botaoTentarNovamente}
                onPress={() => setTentativa(valor => valor + 1)}
              >
                <Text style={styles.textoTentarNovamente}>
                  Tentar novamente
                </Text>
              </Pressable>
            </View>
          ) : horarios.length === 0 ? (
            <View style={styles.semHorarios}>
              <Text style={styles.textoSemHorarios}>
                Não há horários disponíveis para esta data e duração.
              </Text>
            </View>
          ) : (
            <>
              <View style={styles.listaHorarios}>
                {horarios.map((horario) => {
                  const selecionado = horarioSelecionado === horario;

                  return (
                    <Pressable
                      key={horario}
                      style={[
                        styles.opcaoHorario,
                        selecionado && styles.opcaoHorarioSelecionada,
                      ]}
                      onPress={() => setHorarioSelecionado(horario)}
                    >
                      <Text
                        style={[
                          styles.textoHorario,
                          selecionado && styles.textoHorarioSelecionado,
                        ]}
                      >
                        {horario}
                      </Text>
                    </Pressable>
                  );
                })}
              </View>

              {horarioSelecionado && (
                <View style={styles.resumoSelecao}>
                  <Text style={styles.textoResumo}>
                    Horário selecionado: {horarioSelecionado}
                  </Text>

                  <Text style={styles.textoResumo}>
                    Duração: {duracaoHoras}{' '}
                    {duracaoHoras === 1 ? 'hora' : 'horas'}
                  </Text>

                  <Pressable
                    style={styles.botaoContinuar}
                    onPress={continuarParaResumo}
                    disabled={!onContinuarReserva}
                  >
                    <Text style={styles.textoBotaoContinuar}>
                      Continuar para o resumo
                    </Text>
                  </Pressable>
                </View>
              )}
            </>
          )}
        </View>
        <AvaliacoesQuadra id={quadraId} />
      </ScrollView>
    </View>
  );
}
