import { router } from 'expo-router';
import { useSessao } from '../../App';
import LoginScreen from '../screens/LoginScreen';

export default function Login() {
  const { setUsuario, avisoLogin, setAvisoLogin } = useSessao();
  return <LoginScreen aviso={avisoLogin} onLoginSucesso={conta => {
    setAvisoLogin('');
    setUsuario(conta);
  }} onIrParaCadastro={() => router.push('/cadastro')} />;
}
