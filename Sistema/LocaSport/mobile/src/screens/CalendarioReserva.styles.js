import { StyleSheet } from 'react-native';
import { cores } from '../tema';

export default StyleSheet.create({
  fundo: { flex: 1, justifyContent: 'center', alignItems: 'center', padding: 16, backgroundColor: '#0f2c39a6' },
  cartao: { width: '100%', maxWidth: 410, padding: 12, borderRadius: 18, backgroundColor: cores.branco },
  cabecalho: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' },
  titulo: { color: cores.azulEscuro, fontSize: 18, fontWeight: '800' },
  mes: { color: cores.azulEscuro, fontSize: 15, fontWeight: '700', textTransform: 'capitalize' },
  icone: { minWidth: 44, minHeight: 44, alignItems: 'center', justifyContent: 'center' },
  semana: { flexDirection: 'row' },
  diaSemana: { flex: 1, textAlign: 'center', color: cores.textoSecundario, fontSize: 12, paddingVertical: 7 },
  dia: { flex: 1, minHeight: 42, alignItems: 'center', justifyContent: 'center', borderRadius: 12 },
  numero: { color: cores.azulEscuro, fontSize: 14, fontWeight: '600' },
  inativo: { opacity: 0.35 },
  selecionado: { backgroundColor: cores.azulEscuro },
  numeroSelecionado: { color: cores.branco },
  hoje: { color: '#047857', fontWeight: '700' },
});
