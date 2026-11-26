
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

  conteudoRolagem: {
    flexGrow: 1,
  },

  conteudo: {
    padding: 22,
  },

  titulo: {
    color: cores.texto,
    fontSize: 24,
    fontWeight: '800',
  },

  descricao: {
    color: cores.textoSecundario,
    fontSize: 14,
    lineHeight: 21,
    marginTop: 8,
    marginBottom: 20,
  },

  cartao: {
    backgroundColor: cores.branco,
    borderRadius: 14,
    borderWidth: 1,
    borderColor: cores.borda,
    padding: 17,
    marginBottom: 16,
  },

  tituloSecao: {
    color: cores.texto,
    fontSize: 17,
    fontWeight: '800',
    marginBottom: 14,
  },

  nomeQuadra: {
    color: cores.texto,
    fontSize: 19,
    fontWeight: '800',
  },

  nomeArena: {
    color: cores.verdeEscuro,
    fontSize: 15,
    fontWeight: '700',
    marginTop: 7,
  },

  endereco: {
    color: cores.textoSecundario,
    fontSize: 13,
    lineHeight: 20,
    marginTop: 5,
  },

  divisor: {
    height: 1,
    backgroundColor: cores.borda,
    marginVertical: 16,
  },

  dado: {
    color: cores.texto,
    fontSize: 14,
    lineHeight: 23,
    textTransform: 'capitalize',
  },

  linhaValor: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
    paddingVertical: 10,
    gap: 12,
  },

  rotuloValor: {
    flex: 1,
    color: cores.textoSecundario,
    fontSize: 13,
  },

  valor: {
    color: cores.texto,
    fontSize: 14,
    fontWeight: '700',
  },

  valorDestaque: {
    color: cores.verdeEscuro,
    fontSize: 16,
    fontWeight: '800',
  },

  percentual: {
    color: cores.textoSecundario,
    fontSize: 12,
    textAlign: 'right',
    marginTop: 4,
  },

  observacao: {
    color: cores.textoSecundario,
    fontSize: 12,
    lineHeight: 19,
    borderTopWidth: 1,
    borderTopColor: cores.borda,
    paddingTop: 13,
    marginTop: 10,
  },

  opcaoPagamento: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    borderWidth: 1,
    borderColor: cores.borda,
    borderRadius: 10,
    padding: 14,
    marginBottom: 10,
  },

  opcaoPagamentoSelecionada: {
    borderColor: cores.verde,
    backgroundColor: '#F0F8F3',
  },

  opcaoIndisponivel: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    borderWidth: 1,
    borderColor: cores.borda,
    borderRadius: 10,
    padding: 14,
    marginBottom: 10,
    opacity: 0.6,
  },

  nomePagamento: {
    color: cores.texto,
    fontSize: 14,
    fontWeight: '800',
  },

  textoStatusCartao: {
    color: cores.textoSecundario,
    fontSize: 13,
    marginTop: 12,
  },

  descricaoPagamento: {
    color: cores.textoSecundario,
    fontSize: 12,
    marginTop: 4,
  },

  selecionado: {
    color: cores.verdeEscuro,
    fontSize: 20,
    fontWeight: '800',
  },

  indisponivel: {
    color: cores.textoSecundario,
    fontSize: 11,
    fontWeight: '700',
  },

  instrucaoPix: {
    color: cores.textoSecundario,
    fontSize: 13,
    lineHeight: 20,
  },

  qrCode: {
    width: 220,
    height: 220,
    alignSelf: 'center',
    marginVertical: 18,
  },

  codigoPixContainer: {
    backgroundColor: cores.fundo,
    borderRadius: 10,
    padding: 12,
    marginTop: 10,
  },

  rotuloCodigoPix: {
    color: cores.textoSecundario,
    fontSize: 12,
    fontWeight: '700',
    marginBottom: 8,
  },

  codigoPix: {
    color: cores.texto,
    fontSize: 12,
    lineHeight: 19,
  },

  avisoPix: {
    color: cores.textoSecundario,
    fontSize: 13,
    lineHeight: 20,
    marginTop: 15,
  },

  avisoPendente: {
    color: cores.textoSecundario,
    fontSize: 12,
    lineHeight: 19,
    marginTop: 15,
  },

  aguardandoPagamento: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
    marginTop: 15,
  },

  textoAguardando: {
    flex: 1,
    color: cores.textoSecundario,
    fontSize: 12,
    lineHeight: 19,
  },

  pagamentoAprovado: {
    backgroundColor: '#ecfdf5',
    borderWidth: 1,
    borderColor: '#a7f3d0',
    color: '#047857',
    fontSize: 14,
    fontWeight: '700',
    padding: 12,
    borderRadius: 10,
    marginTop: 15,
  },

  pagamentoEncerrado: {
    backgroundColor: '#fef2f2',
    borderWidth: 1,
    borderColor: '#fecaca',
    color: '#b91c1c',
    fontSize: 13,
    padding: 12,
    borderRadius: 10,
    marginTop: 15,
  },

  prazoPix: {
    backgroundColor: '#fef3c7',
    color: '#78350f',
    borderRadius: 10,
    padding: 12,
    marginTop: 8,
    fontSize: 14,
    fontWeight: '700',
  },

  fundoConfirmacao: {
    flex: 1,
    justifyContent: 'center',
    alignItems: 'center',
    padding: 16,
    backgroundColor: '#0f2c39a6',
  },

  cartaoConfirmacao: {
    width: '100%',
    maxWidth: 440,
    maxHeight: '90%',
    backgroundColor: cores.branco,
    padding: 18,
    borderRadius: 18,
  },

  caixaErro: {
    backgroundColor: cores.branco,
    borderWidth: 1,
    borderColor: '#D9534F',
    borderRadius: 10,
    padding: 13,
    marginBottom: 14,
  },

  textoErro: {
    color: '#B42318',
    fontSize: 13,
    lineHeight: 19,
  },

  botaoConfirmar: {
    backgroundColor: cores.verdeEscuro,
    paddingVertical: 16,
    paddingHorizontal: 18,
    borderRadius: 11,
    alignItems: 'center',
    justifyContent: 'center',
    minHeight: 52,
    marginTop: 4,
  },

  botaoDesabilitado: {
    opacity: 0.65,
  },

  textoBotaoConfirmar: {
    color: cores.branco,
    fontSize: 15,
    fontWeight: '800',
    textAlign: 'center',
  },

  rodape: {
    color: cores.textoSecundario,
    fontSize: 11,
    lineHeight: 17,
    textAlign: 'center',
    marginTop: 16,
    marginBottom: 15,
  },
});

export default styles;
