import { useCallback, useState } from 'react';
import { ScrollView, Text, View } from 'react-native';
import { router, useLocalSearchParams } from 'expo-router';
import { requisicaoAutenticada } from '../../auth';
import { dataBrasileira, horaCurta, moeda, useConsulta } from '../../cliente';
import { dataHoraReserva } from '../../notificacoes';
import { Acao, Cabecalho, Estado } from '../../screens/Cliente';
import CancelarReservaModal, { consultarCancelamento } from '../../screens/CancelarReservaModal';
import styles from '../../screens/Cliente.styles';

export default function DetalhesMinhaReserva() {
  const { id } = useLocalSearchParams();
  const consultar = useCallback(() => requisicaoAutenticada(`/api/cliente/reservas/${id}/detalhes`, 'GET'), [id]);
  const consultarPrevia = useCallback(() => consultarCancelamento(id), [id]);
  const previa = useConsulta(consultarPrevia, null);
  const { dados, erro, carregando, carregar } = useConsulta(consultar, null);
  const [cancelando, setCancelando] = useState(false);
  const [sucesso, setSucesso] = useState(false);
  const valor = numero => numero == null ? '—' : moeda.format(numero);

  const grupos = dados && [
    ['Reserva', [['Arena', dados.arena], ['Quadra', dados.quadra], ['Modalidade', dados.modalidade],
      ['Data', dataBrasileira(dados.data)], ['Horário', `${horaCurta(dados.inicio)}–${horaCurta(dados.fim)}`],
      ['Duração', dados.duracao == null ? null : `${dados.duracao} min`], ['Criação', dados.criadaEm ? dataHoraReserva(dados.criadaEm) : dataBrasileira(dados.dataCriacao)],
      ['Status', dados.statusReserva]]],
    ['Pagamento', [['Total da locação', valor(dados.valorTotal)], ['Taxa de reserva', valor(dados.valorTaxa)],
      ['Taxa paga', valor(dados.valorPago)], ['Restante na arena', valor(dados.valorRestante)],
      ['Forma de pagamento', dados.formaPagamento], ['Status', dados.statusPagamento],
      ['Confirmação', dataHoraReserva(dados.confirmacaoPagamento)]]],
    ...(dados.statusReserva?.toLowerCase() === 'cancelada' ? [['Cancelamento', [
      ['Motivo', dados.motivo], ['Data', dataHoraReserva(dados.canceladaEm)], ['Estorno', dados.statusEstorno],
      ['Valor estornado', valor(dados.valorEstornado)], ['Data do estorno', dataHoraReserva(dados.dataEstorno)],
      ['Taxa retida', valor(dados.valorRetido)],
    ]]] : []),
  ];

  return <View style={styles.fundo}>
    <Cabecalho titulo={`Reserva #${id}`}><Acao titulo="Voltar" onPress={() => router.canGoBack() ? router.back() : router.replace('/reservas')} /></Cabecalho>
    <ScrollView contentContainerStyle={styles.conteudo}>
      {!!sucesso && <Text style={styles.texto}>Reserva cancelada.</Text>}
      {(carregando || erro) && <Estado carregando={carregando} erro={erro} carregar={carregar} />}
      {!erro && grupos?.map(([titulo, campos]) => <View key={titulo} style={styles.painel}>
        <Text style={styles.titulo}>{titulo}</Text>
        {campos.map(([nome, valorCampo]) => <Text key={nome} style={styles.texto}>{nome}: {valorCampo ?? '—'}</Text>)}
      </View>)}
      {!!dados && !erro && !!previa.erro && <Estado erro={previa.erro} carregar={previa.carregar} />}
      {!carregando && !erro && !sucesso && !previa.carregando && !previa.erro && previa.dados?.permitido && <Acao titulo="Cancelar reserva" perigo onPress={() => setCancelando(true)} />}
    </ScrollView>
    {cancelando && <CancelarReservaModal id={id} fechar={() => setCancelando(false)} concluido={() => {
      setCancelando(false); setSucesso(true); carregar(); previa.carregar();
    }} />}
  </View>;
}

