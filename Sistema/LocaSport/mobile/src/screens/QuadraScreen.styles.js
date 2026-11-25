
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
    marginBottom: 20,
  },

  subtitulo: {
    color: cores.texto,
    fontSize: 15,
    fontWeight: '700',
    marginTop: 20,
    marginBottom: 12,
  },

  navegacaoData: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    backgroundColor: cores.branco,
    borderRadius: 12,
    padding: 10,
    borderWidth: 1,
    borderColor: cores.borda,
  },

  botaoData: {
    width: 40,
    height: 40,
    borderRadius: 10,
    backgroundColor: cores.azulEscuro,
    alignItems: 'center',
    justifyContent: 'center',
  },

  textoBotaoData: {
    color: cores.branco,
    fontSize: 27,
    fontWeight: '700',
    lineHeight: 30,
  },

  textoDesabilitado: {
    opacity: 0.35,
  },

  dataCentral: {
    flex: 1,
    alignItems: 'center',
    paddingHorizontal: 5,
  },

  textoData: {
    color: cores.texto,
    fontSize: 13,
    fontWeight: '700',
    textAlign: 'center',
    textTransform: 'capitalize',
  },

  linkHoje: {
    color: cores.verdeEscuro,
    fontSize: 12,
    fontWeight: '700',
    marginTop: 5,
  },

  opcoesDuracao: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 8,
  },

  opcaoDuracao: {
    paddingVertical: 11,
    paddingHorizontal: 14,
    borderRadius: 10,
    borderWidth: 1,
    borderColor: cores.borda,
    backgroundColor: cores.branco,
  },

  opcaoDuracaoSelecionada: {
    backgroundColor: cores.azulEscuro,
    borderColor: cores.azulEscuro,
  },

  textoDuracao: {
    color: cores.texto,
    fontSize: 13,
    fontWeight: '700',
  },

  textoDuracaoSelecionada: {
    color: cores.branco,
  },

  listaHorarios: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 10,
  },

  opcaoHorario: {
    minWidth: 76,
    paddingVertical: 13,
    paddingHorizontal: 15,
    borderRadius: 10,
    borderWidth: 1,
    borderColor: cores.borda,
    backgroundColor: cores.branco,
    alignItems: 'center',
  },

  opcaoHorarioSelecionada: {
    backgroundColor: cores.verdeEscuro,
    borderColor: cores.verdeEscuro,
  },

  textoHorario: {
    color: cores.texto,
    fontSize: 15,
    fontWeight: '700',
  },

  textoHorarioSelecionado: {
    color: cores.branco,
  },

  estadoConsulta: {
    alignItems: 'center',
    paddingVertical: 25,
  },

  textoEstado: {
    color: cores.textoSecundario,
    fontSize: 14,
    marginTop: 12,
  },

  semHorarios: {
    backgroundColor: cores.branco,
    borderRadius: 12,
    borderWidth: 1,
    borderColor: cores.borda,
    padding: 18,
  },

  textoSemHorarios: {
    color: cores.textoSecundario,
    fontSize: 14,
    lineHeight: 21,
    textAlign: 'center',
  },

  mensagemErro: {
    backgroundColor: cores.branco,
    borderRadius: 12,
    borderWidth: 1,
    borderColor: '#D9534F',
    padding: 16,
  },

  textoErro: {
    color: '#B42318',
    fontSize: 14,
    lineHeight: 21,
  },

  botaoTentarNovamente: {
    backgroundColor: cores.azulEscuro,
    padding: 12,
    borderRadius: 10,
    alignItems: 'center',
    marginTop: 14,
  },

  textoTentarNovamente: {
    color: cores.branco,
    fontSize: 14,
    fontWeight: '700',
  },

  resumoSelecao: {
    backgroundColor: cores.branco,
    borderRadius: 12,
    borderWidth: 1,
    borderColor: cores.verde,
    padding: 15,
    marginTop: 18,
  },

  textoResumo: {
    color: cores.texto,
    fontSize: 14,
    fontWeight: '700',
    marginVertical: 3,
  },

  botaoContinuar: {
    backgroundColor: cores.verdeEscuro,
    paddingVertical: 15,
    paddingHorizontal: 18,
    borderRadius: 10,
    alignItems: 'center',
    justifyContent: 'center',
    marginTop: 18,
  },

  textoBotaoContinuar: {
    color: cores.branco,
    fontSize: 15,
    fontWeight: '800',
  },
});

export default styles;
