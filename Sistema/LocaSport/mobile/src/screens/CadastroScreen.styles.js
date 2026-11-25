
import { StyleSheet } from 'react-native';
import { cores } from '../tema';

export const styles = StyleSheet.create({
  tela: {
    flex: 1,
    backgroundColor: cores.azulEscuro,
  },
  conteudo: {
    flexGrow: 1,
    justifyContent: 'center',
    padding: 24,
  },
  marca: {
    marginBottom: 24,
  },
  logo: {
    color: cores.branco,
    fontSize: 32,
    fontWeight: '800',
    letterSpacing: 2,
    marginBottom: 10,
  },
  linhaVerde: {
    width: 56,
    height: 4,
    borderRadius: 2,
    backgroundColor: cores.verde,
    marginBottom: 12,
  },
  subtitulo: {
    color: cores.placeholder,
    fontSize: 12,
    fontWeight: '600',
    letterSpacing: 2,
  },
  card: {
    backgroundColor: cores.branco,
    borderRadius: 16,
    padding: 24,
  },
  titulo: {
    fontSize: 24,
    fontWeight: '700',
    color: cores.texto,
    marginBottom: 4,
  },
  descricao: {
    fontSize: 14,
    color: cores.textoSecundario,
    marginBottom: 22,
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
    fontSize: 15,
    color: cores.texto,
    marginBottom: 16,
  },
  mensagemErro: {
    backgroundColor: cores.erroFundo,
    borderWidth: 1,
    borderColor: cores.erroBorda,
    color: cores.erro,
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
    marginTop: 4,
  },
  botaoPressionado: {
    backgroundColor: cores.verdeEscuro,
  },
  textoBotao: {
    color: cores.branco,
    fontSize: 16,
    fontWeight: '600',
  },
  areaLogin: {
    flexDirection: 'row',
    justifyContent: 'center',
    alignItems: 'center',
    gap: 5,
    marginTop: 22,
  },
  textoLogin: {
    color: cores.textoSecundario,
    fontSize: 13,
  },
  linkLogin: {
    color: cores.verdeEscuro,
    fontSize: 13,
    fontWeight: '700',
  },
});
