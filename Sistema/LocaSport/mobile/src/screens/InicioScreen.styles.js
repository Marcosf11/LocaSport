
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
    paddingBottom: 25,
  },

  cardQuadra: {
    backgroundColor: cores.branco,
    borderRadius: 16,
    marginBottom: 18,
    overflow: 'hidden',
    borderWidth: 1,
    borderColor: cores.borda,
  },

  fotoQuadra: {
    width: '100%',
    height: 185,
    backgroundColor: cores.fundo,
  },

  fotoSemImagem: {
    width: '100%',
    height: 185,
    backgroundColor: cores.azulEscuro,
    alignItems: 'center',
    justifyContent: 'center',
  },

  textoSemImagem: {
    color: cores.branco,
    fontSize: 14,
    fontWeight: '600',
  },

  informacoesQuadra: {
    padding: 17,
  },

  nomeQuadra: {
    color: cores.texto,
    fontSize: 18,
    fontWeight: '800',
  },

  nomeArena: {
    color: cores.verdeEscuro,
    fontSize: 15,
    fontWeight: '700',
    marginTop: 9,
  },

  enderecoArena: {
    color: cores.textoSecundario,
    fontSize: 13,
    marginTop: 5,
    lineHeight: 19,
  },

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

  modalidade: {
    color: '#64748B',
    fontSize: 14,
    fontWeight: '500',
    marginTop: 5,
  },

  preco: {
    color: '#16A34A',
    fontSize: 17,
    fontWeight: '700',
    marginTop: 8,
    marginBottom: 5,
  },
});

export default styles;
