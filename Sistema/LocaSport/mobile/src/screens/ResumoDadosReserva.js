import { ActivityIndicator, Text, View } from 'react-native';
import Ionicons from '@expo/vector-icons/Ionicons';
import { cores } from '../tema';
import styles from './ResumoDadosReserva.styles';

function Item({ icone, children }) {
  return (
    <View style={styles.item}>
      <View style={styles.icone}>
        <Ionicons name={icone} size={19} color={cores.azulEscuro} />
      </View>
      <View style={styles.itemTexto}>{children}</View>
    </View>
  );
}

export function LocalDaReserva({ nomeQuadra, nomeArena, endereco, data, horario, duracao }) {
  return (
    <View style={styles.cartao}>
      <Text style={styles.titulo} accessibilityRole="header">Local da partida</Text>
      <Item icone="location-outline">
        <Text style={styles.principal}>{nomeQuadra}</Text>
        <Text style={styles.secundario}>{nomeArena}</Text>
        {!!endereco && <Text style={styles.secundario}>{endereco}</Text>}
      </Item>
      <View style={styles.divisor} />
      <Text style={styles.titulo} accessibilityRole="header">Data e horário</Text>
      <Item icone="calendar-outline"><Text style={styles.principal}>{data}</Text></Item>
      <Item icone="time-outline">
        <Text style={styles.principal}>{horario}</Text>
        <Text style={styles.secundario}>{duracao} {duracao === 1 ? 'hora' : 'horas'}</Text>
      </Item>
    </View>
  );
}

function LinhaValor({ rotulo, valor, restante }) {
  return (
    <View style={[styles.linha, restante && styles.linhaRestante]}>
      <Text style={styles.rotulo}>{rotulo}</Text>
      <Text style={styles.principal}>{valor}</Text>
    </View>
  );
}

export function ValoresDaReserva({ valores, formatarMoeda, calculando, pago, encerrado }) {
  return (
    <View style={styles.cartao}>
      <Text style={styles.titulo} accessibilityRole="header">Valores da reserva</Text>
      {calculando ? (
        <View style={styles.item}>
          <ActivityIndicator color={cores.verde} />
          <Text style={styles.secundario}>Calculando os valores da reserva...</Text>
        </View>
      ) : (
        <>
          <View style={styles.taxa}>
            <Item icone="wallet-outline">
              <Text style={styles.rotuloTaxa}>{valores?.percentualTaxa === 0 ? 'Sem antecipação' : pago ? 'Taxa de reserva paga' : encerrado ? 'Taxa de reserva' : 'Pagar agora'}</Text>
              <Text style={styles.valorTaxa}>{formatarMoeda(valores?.valorTaxa)}</Text>
              <Text style={styles.secundario}>
                {pago || encerrado ? 'Taxa aplicada' : 'Taxa de reserva'}{valores?.percentualTaxa != null ? ` · ${valores.percentualTaxa}%` : ''}
              </Text>
            </Item>
          </View>
          <LinhaValor rotulo="Valor total da locação" valor={formatarMoeda(valores?.valorTotal)} />
          <LinhaValor rotulo="Restante a pagar na arena" valor={formatarMoeda(valores?.valorRestante)} restante />
        </>
      )}
      {valores?.percentualTaxa !== 0 && <Text style={styles.secundario}>
        Somente a taxa de reserva é paga pelo aplicativo. O restante é pago diretamente à arena.
      </Text>}
    </View>
  );
}
