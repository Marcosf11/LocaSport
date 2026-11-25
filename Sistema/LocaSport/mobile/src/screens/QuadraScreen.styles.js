
import { StyleSheet } from 'react-native';
import { cores } from '../tema';

const styles = StyleSheet.create({
  tela: {
    flex: 1,
    backgroundColor: cores.fundo,
  },

  cabecalho: {
    backgroundColor: cores.azulEscuro,
    paddingTop: 50,
    paddingHorizontal: 20,
    paddingBottom: 18,
    flexDirection: 'row',
    alignItems: 'center',
  },

  botaoVoltar: {
    marginRight: 20,
    paddingVertical: 5,
  },

  textoVoltar: {
    color: cores.branco,
    fontSize: 16,
    fontWeight: '700',
  },

  marca: {
    color: cores.verde,
    fontSize: 17,
    fontWeight: '800',
  },

  foto: {
    width: '100%',
    height: 240,
    backgroundColor: cores.fundo,
  },

  fotoSemImagem: {
    height: 240,
    backgroundColor: cores.azulEscuro,
    alignItems: 'center',
    justifyContent: 'center',
  },

  textoSemImagem: {
    color: cores.branco,
    fontSize: 14,
  },

  conteudo: {
    padding: 22,
  },

  nomeQuadra: {
    color: cores.texto,
    fontSize: 24,
    fontWeight: '800',
  },

  modalidade: {
    color: cores.textoSecundario,
    fontSize: 15,
    marginTop: 7,
  },

  preco: {
    color: cores.verdeEscuro,
    fontSize: 19,
    fontWeight: '800',
    marginTop: 12,
  },

  divisor: {
    height: 1,
    backgroundColor: cores.borda,
    marginVertical: 22,
  },

  titulo: {
    color: cores.texto,
    fontSize: 18,
    fontWeight: '800',
    marginBottom: 10,
  },

  nomeArena: {
    color: cores.verdeEscuro,
    fontSize: 16,
    fontWeight: '700',
  },

  endereco: {
    color: cores.textoSecundario,
    fontSize: 14,
    lineHeight: 21,
    marginTop: 6,
  },

  descricao: {
    color: cores.textoSecundario,
    fontSize: 14,
    lineHeight: 21,
  },

  botaoIndisponivel: {
    backgroundColor: cores.borda,
    padding: 16,
    borderRadius: 12,
    alignItems: 'center',
    marginTop: 18,
  },

  textoBotaoIndisponivel: {
    color: cores.textoSecundario,
    fontSize: 14,
    fontWeight: '700',
    textAlign: 'center',
  },
});

export default styles;
