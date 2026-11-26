import { StyleSheet } from 'react-native';
import { cores } from '../tema';

export default StyleSheet.create({
  cartao: {
    backgroundColor: cores.branco,
    borderColor: '#dde7e7',
    borderWidth: 1,
    borderRadius: 18,
    padding: 15,
    gap: 10,
    marginBottom: 12,
  },
  titulo: { color: cores.azulEscuro, fontSize: 16, fontWeight: '800' },
  item: { flexDirection: 'row', alignItems: 'flex-start', gap: 10 },
  itemTexto: { flex: 1, minWidth: 0, gap: 3, alignSelf: 'center' },
  icone: {
    width: 36,
    height: 36,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: '#e8f1f0',
    borderRadius: 10,
  },
  principal: { color: cores.azulEscuro, fontSize: 15, fontWeight: '700' },
  secundario: { color: '#48616c', fontSize: 13, lineHeight: 18, flexShrink: 1 },
  divisor: { height: StyleSheet.hairlineWidth, backgroundColor: '#d7e4e4', marginVertical: 2 },
  taxa: { backgroundColor: '#e7f6ef', borderRadius: 13, padding: 12 },
  rotuloTaxa: { color: '#136047', fontSize: 14, fontWeight: '800' },
  valorTaxa: { color: '#136047', fontSize: 26, fontWeight: '800' },
  linha: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'baseline', flexWrap: 'wrap', gap: 6, paddingHorizontal: 9 },
  linhaRestante: { backgroundColor: '#eff4f6', paddingVertical: 9, borderRadius: 10 },
  rotulo: { color: '#48616c', fontSize: 14, flexShrink: 1 },
});
