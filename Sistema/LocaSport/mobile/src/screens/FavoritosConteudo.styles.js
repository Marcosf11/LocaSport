import { StyleSheet } from 'react-native';
import { cores } from '../tema';

const borda = '#dbe7e6';
const verdeEscuro = '#07664b';

export default StyleSheet.create({
  conteudo: { width: '100%', maxWidth: 820, alignSelf: 'center', paddingHorizontal: 16, paddingBottom: 20 },
  intro: { paddingTop: 22, paddingBottom: 16, gap: 5 },
  tituloLinha: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', flexWrap: 'wrap', gap: 8 },
  titulo: { color: cores.azulEscuro, fontSize: 28, fontWeight: '800', letterSpacing: -0.8 },
  subtitulo: { color: '#48616c', fontSize: 14, lineHeight: 20 },
  contagem: { flexDirection: 'row', alignItems: 'center', gap: 5, borderRadius: 20, paddingVertical: 6, paddingHorizontal: 11, backgroundColor: '#e1f5eb' },
  contagemTexto: { color: verdeEscuro, fontWeight: '800', fontSize: 14 },
  linha: { gap: 14 },
  celula: { width: '48.7%', flexGrow: 0, marginBottom: 14 },
  celulaUnica: { marginBottom: 14 },
  card: { flex: 1, borderRadius: 19, borderWidth: 1, borderColor: borda, backgroundColor: cores.branco, elevation: 2, shadowColor: '#0f2c39', shadowOpacity: 0.1, shadowRadius: 9, shadowOffset: { width: 0, height: 3 } },
  capa: { aspectRatio: 1.83, borderTopLeftRadius: 18, borderTopRightRadius: 18, overflow: 'hidden', backgroundColor: '#dcefe9', justifyContent: 'center', alignItems: 'center' },
  imagem: { width: '100%', height: '100%' },
  coracao: { position: 'absolute', top: 10, right: 10, width: 45, height: 45, borderRadius: 24, backgroundColor: cores.branco, alignItems: 'center', justifyContent: 'center', elevation: 3 },
  coracaoInativo: { opacity: 0.75 },
  dados: { padding: 14, gap: 5 },
  nome: { color: cores.azulEscuro, fontSize: 19, fontWeight: '800' },
  arena: { color: '#345665', fontSize: 14, fontWeight: '600', marginBottom: 3 },
  info: { flexDirection: 'row', alignItems: 'center', gap: 4, flexShrink: 1 },
  infoTexto: { color: '#48616c', fontSize: 13, flexShrink: 1 },
  metadados: { flexDirection: 'row', flexWrap: 'wrap', gap: 10, marginTop: 5 },
  rodape: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', flexWrap: 'wrap', gap: 10, borderTopWidth: 1, borderTopColor: borda, marginTop: 8, paddingTop: 11 },
  precoArea: { flexShrink: 1, gap: 2 },
  preco: { color: verdeEscuro, fontSize: 17, fontWeight: '800' },
  hora: { color: '#48616c', fontSize: 12, fontWeight: '600' },
  botao: { flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: 7, minHeight: 44, paddingHorizontal: 11, paddingVertical: 8, borderRadius: 10, backgroundColor: verdeEscuro },
  botaoPressionado: { backgroundColor: '#064c38' },
  botaoTexto: { color: cores.branco, fontSize: 13, fontWeight: '700', flexShrink: 1 },
  vazio: { borderWidth: 1, borderColor: borda, backgroundColor: cores.branco, borderRadius: 19, padding: 22, alignItems: 'center', gap: 12 },
  iconeVazio: { width: 62, height: 62, borderRadius: 31, backgroundColor: '#e1f5eb', alignItems: 'center', justifyContent: 'center' },
  tituloVazio: { color: cores.azulEscuro, textAlign: 'center', fontSize: 18, fontWeight: '800' },
  textoVazio: { color: '#48616c', textAlign: 'center', fontSize: 14, lineHeight: 20 },
});
