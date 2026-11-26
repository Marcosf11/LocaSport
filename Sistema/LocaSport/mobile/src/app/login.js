import { router } from 'expo-router';
import { useSessao } from '../../App';
import LoginScreen from '../screens/LoginScreen';

export default function Login() {
  const { setUsuario } = useSessao();
  return <LoginScreen onLoginSucesso={setUsuario} onIrParaCadastro={() => router.push('/cadastro')} />;
}
