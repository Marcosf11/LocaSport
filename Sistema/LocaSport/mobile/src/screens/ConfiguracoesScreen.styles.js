import { StyleSheet } from 'react-native';
import { cores } from '../tema';

export const styles = StyleSheet.create({
  tela: {
    flex: 1,
    backgroundColor: cores.fundo,
  },
  titulo: {
    color: cores.azulEscuro,
    fontSize: 24,
    fontWeight: '700',
  },
  conteudo: {
    width: '100%',
    maxWidth: 680,
    alignSelf: 'center',
    padding: 16,
    gap: 16,
  },
  card: {
    backgroundColor: cores.branco,
    borderRadius: 14,
    borderWidth: 1,
    borderColor: '#e2e8f0',
    padding: 20,
  },
  tituloCard: {
    fontSize: 17,
    fontWeight: '700',
    color: cores.texto,
    marginBottom: 4,
  },
  descricaoCard: {
    fontSize: 13,
    color: cores.textoSecundario,
    marginBottom: 18,
  },
  rotulo: {
    fontSize: 13,
    fontWeight: '600',
    color: cores.rotulo,
    marginBottom: 6,
  },
  input: {
    borderWidth: 1,
    borderColor: cores.borda,
    borderRadius: 8,
    paddingHorizontal: 14,
    paddingVertical: 12,
    fontSize: 16,
    color: cores.texto,
    marginBottom: 14,
  },
  inputDesativado: {
    backgroundColor: '#f1f5f9',
    color: cores.textoSecundario,
  },
  linhaMostrar: {
    alignSelf: 'flex-start',
    marginBottom: 14,
  },
  textoMostrar: {
    color: cores.verdeEscuro,
    fontWeight: '600',
    fontSize: 13,
  },
  avisoErro: {
    backgroundColor: cores.erroFundo,
    borderWidth: 1,
    borderColor: cores.erroBorda,
    color: cores.erro,
    fontSize: 13,
    padding: 10,
    borderRadius: 8,
    marginBottom: 12,
  },
  avisoSucesso: {
    backgroundColor: '#ecfdf5',
    borderWidth: 1,
    borderColor: '#a7f3d0',
    color: '#047857',
    fontSize: 13,
    padding: 10,
    borderRadius: 8,
    marginBottom: 12,
  },
  botao: {
    backgroundColor: cores.verde,
    borderRadius: 8,
    paddingVertical: 14,
    alignItems: 'center',
  },
  botaoPressionado: {
    backgroundColor: cores.verdeEscuro,
  },
  botaoDesativado: {
    backgroundColor: cores.verdeClaro,
  },
  textoBotao: {
    color: cores.branco,
    fontSize: 15,
    fontWeight: '600',
  },
});
