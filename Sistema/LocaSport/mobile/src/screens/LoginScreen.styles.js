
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
    marginBottom: 32,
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
    marginBottom: 24,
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
    marginBottom: 16,
  },
  inputSenha: {
    paddingRight: 84,
  },
  inputErro: {
    borderColor: '#ef4444',
  },
  botaoMostrar: {
    position: 'absolute',
    right: 12,
    top: 13,
  },
  textoMostrar: {
    color: cores.verdeEscuro,
    fontWeight: '600',
    fontSize: 13,
  },
  avisoLogin: {
    backgroundColor: '#dcfce7',
    color: '#166534',
    borderRadius: 8,
    padding: 10,
    fontSize: 13,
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
  botaoDesativado: {
    backgroundColor: cores.verdeClaro,
  },
  textoBotao: {
    color: cores.branco,
    fontSize: 16,
    fontWeight: '600',
  },
  areaCadastro: {
    flexDirection: 'row',
    justifyContent: 'center',
    alignItems: 'center',
    marginTop: 22,
    gap: 5,
  },
  textoCadastro: {
    color: cores.textoSecundario,
    fontSize: 13,
  },
  linkCadastro: {
    color: cores.verdeEscuro,
    fontSize: 13,
    fontWeight: '700',
  },
});
