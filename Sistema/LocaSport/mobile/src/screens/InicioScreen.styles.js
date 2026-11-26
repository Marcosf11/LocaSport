import { StyleSheet } from 'react-native';
import { cores } from '../tema';

const styles = StyleSheet.create({
  tela: {
    flex: 1,
    backgroundColor: cores.fundo,
  },

  cabecalho: {
    backgroundColor: cores.azulEscuro,
    paddingHorizontal: 24,
    paddingTop: 55,
    paddingBottom: 28,
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
  },

  identificacao: {
    flex: 1,
  },

  marca: {
    color: cores.verde,
    fontSize: 15,
    fontWeight: '800',
    marginBottom: 15,
  },

  saudacao: {
    color: cores.branco,
    fontSize: 25,
    fontWeight: '800',
  },

  subtitulo: {
    color: cores.branco,
    opacity: 0.8,
    fontSize: 14,
    marginTop: 7,
  },

  acoesCabecalho: {
    flexDirection: 'row',
    alignItems: 'center',
  },

  botaoSair: {
    paddingVertical: 9,
    paddingHorizontal: 15,
    borderWidth: 1,
    borderColor: cores.branco,
    borderRadius: 10,
    marginLeft: 12,
  },

  textoSair: {
    color: cores.branco,
    fontSize: 13,
    fontWeight: '700',
  },

  conteudo: {
    flex: 1,
    paddingHorizontal: 20,
    paddingTop: 25,
  },

  tituloSecao: {
    color: cores.texto,
    fontSize: 22,
    fontWeight: '800',
  },

  descricaoSecao: {
    color: cores.textoSecundario,
    fontSize: 14,
    marginTop: 6,
    marginBottom: 20,
  },

  lista: {
    flex: 1,
  },

  listaConteudo: {
    paddingBottom: 28,
  },

  /* --- CARD DA QUADRA --- */
  cardQuadra: {
    backgroundColor: cores.branco,
    borderRadius: 18,
    marginBottom: 20,
    overflow: 'hidden',
    borderWidth: 1,
    borderColor: cores.borda,
    // Sombra suave (Android + iOS)
    elevation: 3,
    shadowColor: '#0F172A',
    shadowOffset: { width: 0, height: 4 },
    shadowOpacity: 0.06,
    shadowRadius: 10,
  },

  cardQuadraPressionado: {
    opacity: 0.94,
    transform: [{ scale: 0.99 }],
  },

  imagemContainer: {
    position: 'relative',
    width: '100%',
    height: 165,
    backgroundColor: cores.fundo,
  },

  fotoQuadra: {
    width: '100%',
    height: '100%',
  },

  fotoSemImagem: {
    width: '100%',
    height: '100%',
    backgroundColor: cores.azulEscuro,
    alignItems: 'center',
    justifyContent: 'center',
  },

  textoSemImagem: {
    color: cores.branco,
    fontSize: 14,
    fontWeight: '600',
  },

  badgeModalidade: {
    position: 'absolute',
    top: 12,
    left: 12,
    backgroundColor: 'rgba(15, 36, 38, 0.85)',
    paddingVertical: 5,
    paddingHorizontal: 12,
    borderRadius: 20,
  },

  textoBadgeModalidade: {
    color: cores.branco,
    fontSize: 12,
    fontWeight: '700',
    letterSpacing: 0.2,
  },

  informacoesQuadra: {
    padding: 16,
  },

  nomeQuadra: {
    color: cores.texto,
    fontSize: 18,
    fontWeight: '800',
  },

  blocoLocal: {
    marginTop: 6,
  },

  nomeArena: {
    color: cores.verdeEscuro,
    fontSize: 14,
    fontWeight: '700',
  },

  enderecoArena: {
    color: cores.textoSecundario,
    fontSize: 13,
    marginTop: 2,
  },

  divisor: {
    height: 1,
    backgroundColor: cores.borda,
    marginVertical: 14,
  },

  rodapeCard: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
  },

  blocoPreco: {
    flex: 1,
    paddingRight: 10,
  },

  labelPreco: {
    color: cores.textoSecundario,
    fontSize: 11,
    fontWeight: '500',
    marginBottom: 1,
  },

  linhaValor: {
    flexDirection: 'row',
    alignItems: 'baseline',
  },

  valorPreco: {
    color: '#16A34A',
    fontSize: 18,
    fontWeight: '800',
  },

  unidadePreco: {
    color: cores.textoSecundario,
    fontSize: 12,
    fontWeight: '500',
  },

  precoNaoInformado: {
    color: cores.textoSecundario,
    fontSize: 14,
    fontWeight: '600',
  },

  botaoDetalhes: {
    backgroundColor: '#DCFCE7',
    paddingVertical: 9,
    paddingHorizontal: 14,
    borderRadius: 10,
  },

  textoBotaoDetalhes: {
    color: cores.verdeEscuro,
    fontSize: 13,
    fontWeight: '700',
  },

  /* --- ESTADOS (LOADING / ERRO / VAZIO) --- */
  estado: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: 20,
  },

  textoEstado: {
    color: cores.textoSecundario,
    fontSize: 14,
    marginTop: 12,
  },

  textoErro: {
    color: cores.erro,
    fontSize: 14,
    textAlign: 'center',
    lineHeight: 21,
  },

  botaoTentarNovamente: {
    backgroundColor: cores.verde,
    paddingVertical: 12,
    paddingHorizontal: 22,
    borderRadius: 10,
    marginTop: 18,
  },

  textoBotaoTentarNovamente: {
    color: cores.branco,
    fontSize: 14,
    fontWeight: '700',
  },

  estadoVazio: {
    backgroundColor: cores.branco,
    borderRadius: 14,
    padding: 22,
    alignItems: 'center',
    borderWidth: 1,
    borderColor: cores.borda,
  },

  tituloVazio: {
    color: cores.texto,
    fontSize: 16,
    fontWeight: '700',
    textAlign: 'center',
  },

  textoVazio: {
    color: cores.textoSecundario,
    fontSize: 13,
    textAlign: 'center',
    marginTop: 8,
    lineHeight: 20,
  },
});

export default styles;