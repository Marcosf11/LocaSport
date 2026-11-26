import { StyleSheet } from 'react-native';
import { cores } from '../tema';

export default StyleSheet.create({
  fundo: { flex: 1, justifyContent: 'center', alignItems: 'center', padding: 16, backgroundColor: '#0f2c39a6' },
  cartao: { width: '100%', maxWidth: 430, maxHeight: '90%', backgroundColor: cores.branco, padding: 16, borderRadius: 18, gap: 12 },
  conteudo: { gap: 10 },
  prazo: { color: '#78350f', backgroundColor: '#fef3c7', padding: 10, borderRadius: 8, fontWeight: '700' },
  qr: { width: '100%', height: 185, alignSelf: 'center' },
  codigo: { color: cores.azulEscuro, backgroundColor: cores.fundo, padding: 10, borderRadius: 8, fontSize: 13 },
});
