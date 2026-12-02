import { useState } from 'react';
import { Modal, Pressable, Text, View } from 'react-native';
import Ionicons from '@expo/vector-icons/Ionicons';
import { cores } from '../tema';
import styles from './CalendarioReserva.styles';

const diasDaSemana = ['Dom', 'Seg', 'Ter', 'Qua', 'Qui', 'Sex', 'Sáb'];

export default function CalendarioReserva({ selecionada, hoje, onSelecionar, onFechar, embutido = false, titulo = "Data da reserva" }) {
  const [mes, setMes] = useState(() => new Date(selecionada.getFullYear(), selecionada.getMonth(), 1));
  const ano = mes.getFullYear();
  const indiceMes = mes.getMonth();
  const mesAtual = new Date(hoje.getFullYear(), hoje.getMonth(), 1);
  const inicio = mes.getDay();
  const ultimoDia = new Date(ano, indiceMes + 1, 0).getDate();
  const semanas = Math.ceil((inicio + ultimoDia) / 7);

  function mudarMes(direcao) {
    setMes(new Date(ano, indiceMes + direcao, 1));
  }

  const conteudo = <View style={styles.cartao} accessibilityViewIsModal>
          <View style={styles.cabecalho}>
            <Text style={styles.titulo}>{titulo}</Text>
            <Pressable style={styles.icone} accessibilityRole="button" accessibilityLabel="Fechar calendário" onPress={onFechar}>
              <Ionicons name="close" size={24} color={cores.azulEscuro} />
            </Pressable>
          </View>
          <View style={styles.cabecalho}>
            <Pressable style={[styles.icone, mes <= mesAtual && styles.inativo]} disabled={mes <= mesAtual}
              accessibilityRole="button" accessibilityLabel="Mês anterior" onPress={() => mudarMes(-1)}>
              <Ionicons name="chevron-back" size={21} color={cores.azulEscuro} />
            </Pressable>
            <Text accessibilityLiveRegion="polite" style={styles.mes}>
              {mes.toLocaleDateString('pt-BR', { month: 'long', year: 'numeric' })}
            </Text>
            <Pressable style={styles.icone} accessibilityRole="button" accessibilityLabel="Próximo mês" onPress={() => mudarMes(1)}>
              <Ionicons name="chevron-forward" size={21} color={cores.azulEscuro} />
            </Pressable>
          </View>
          <View style={styles.semana}>
            {diasDaSemana.map(dia => <Text key={dia} style={styles.diaSemana}>{dia}</Text>)}
          </View>
          {Array.from({ length: semanas }, (_, semana) => (
            <View key={semana} style={styles.semana}>
              {diasDaSemana.map((dia, coluna) => {
                const numero = semana * 7 + coluna - inicio + 1;
                if (numero < 1 || numero > ultimoDia) return <View key={dia} style={styles.dia} />;
                const data = new Date(ano, indiceMes, numero);
                const indisponivel = data < hoje;
                const ativo = data.getTime() === selecionada.getTime();
                return (
                  <Pressable key={dia} style={[styles.dia, ativo && styles.selecionado]} disabled={indisponivel}
                    accessibilityRole="button" accessibilityState={{ selected: ativo, disabled: indisponivel }}
                    accessibilityLabel={data.toLocaleDateString('pt-BR', { dateStyle: 'full' })}
                    onPress={() => onSelecionar(data)}>
                    <Text style={[styles.numero, indisponivel && styles.inativo, ativo && styles.numeroSelecionado]}>{numero}</Text>
                  </Pressable>
                );
              })}
            </View>
          ))}
          <Pressable style={styles.icone} accessibilityRole="button" onPress={() => onSelecionar(hoje)}>
            <Text style={styles.hoje}>Selecionar hoje</Text>
          </Pressable>
        </View>;
  if (embutido) return conteudo;
  return <Modal transparent animationType="fade" onRequestClose={onFechar}>
    <View style={styles.fundo}>{conteudo}</View>
  </Modal>;
}
