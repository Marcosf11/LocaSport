import Ionicons from '@expo/vector-icons/Ionicons';
import { Text, View } from 'react-native';
import { normalizar } from '../cliente';
import { cores } from '../tema';
import base from './Cliente.styles';
import styles from './ReservasCliente.styles';

const tons = {
  confirmada: base.confirmado, concluida: base.confirmado, aprovado: base.confirmado,
  processado: base.confirmado, estornado: base.confirmado, pendente: base.pendente, solicitado: base.pendente,
  cancelada: base.cancelado, expirado: base.cancelado, expirada: base.cancelado, recusado: base.cancelado,
};

export function StatusReserva({ children, tom }) {
  const status = normalizar(tom || children);
  return <Text style={[base.status, styles.selo, tons[status] ?? (status.startsWith('aguardando ') && base.pendente)]}>
    {children}
  </Text>;
}

export function SecaoReserva({ titulo, icone, children }) {
  return <View style={styles.secao}>
    <View style={styles.tituloSecao}>
      <View style={styles.iconeSecao}><Ionicons name={icone} size={20} color={cores.azulEscuro} /></View>
      <Text accessibilityRole="header" style={base.titulo}>{titulo}</Text>
    </View>
    {children}
  </View>;
}

export function CampoReserva({ titulo, children }) {
  if (children == null || children === '') return null;
  return <View style={styles.campoDetalhe}>
    <Text style={styles.rotulo}>{titulo}</Text>
    <Text style={styles.valor}>{children}</Text>
  </View>;
}
