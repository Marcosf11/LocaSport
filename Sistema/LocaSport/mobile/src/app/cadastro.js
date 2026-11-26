import { router } from 'expo-router';
import { cadastrarUsuario } from '../auth';
import CadastroScreen from '../screens/CadastroScreen';

export default function Cadastro() {
  return <CadastroScreen onCadastrar={cadastrarUsuario} onVoltarLogin={() => router.dismissTo('/login')} />;
}
