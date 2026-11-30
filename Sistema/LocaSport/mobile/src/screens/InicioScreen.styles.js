import { StyleSheet } from 'react-native';
import { cores } from '../tema';

export default StyleSheet.create({
  badgeNotificacoes: {
    position: 'absolute', top: 3, right: 2, minWidth: 18, height: 18,
    paddingHorizontal: 3, borderRadius: 9, backgroundColor: cores.erro,
    alignItems: 'center', justifyContent: 'center',
  },
  textoBadgeNotificacoes: { color: cores.branco, fontSize: 10, fontWeight: '800' },
  local: { alignSelf: 'flex-start', flexDirection: 'row', gap: 6, alignItems: 'center', minHeight: 44 },
  localTexto: { color: cores.azulEscuro, fontSize: 13, flexShrink: 1 },
  busca: { flexDirection: 'row', alignItems: 'center', backgroundColor: cores.branco, borderRadius: 12, paddingHorizontal: 12, borderColor: '#dbe5e7', borderWidth: 1, gap: 8 },
  entradaBusca: { flex: 1, minHeight: 48, color: cores.texto },
  card: { flexDirection: 'row', backgroundColor: cores.branco, borderWidth: 1, borderColor: '#dbe5e7', borderRadius: 16, padding: 8, gap: 3, alignItems: 'flex-start' },
  cardPrincipal: { flex: 1, flexDirection: 'row', alignItems: 'center', gap: 12 },
  foto: { width: 82, height: 94, borderRadius: 10, backgroundColor: '#dceeea', alignItems: 'center', justifyContent: 'center' },
  cardInfo: { flex: 1, paddingVertical: 4, gap: 3 },
  nome: { color: cores.azulEscuro, fontSize: 16, fontWeight: '800' },
  valor: { color: '#07543e', fontSize: 13, fontWeight: '800' },
  favorito: { width: 44, height: 44, alignItems: 'center', justifyContent: 'center' },
  mapa: { height: 310, overflow: 'hidden', borderRadius: 12, backgroundColor: '#dceeea' },
  separador: { height: 10 },
  iframe: { width: '100%', height: '100%', border: 0 },
});
