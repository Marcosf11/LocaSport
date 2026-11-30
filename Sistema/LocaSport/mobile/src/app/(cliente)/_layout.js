import { useEffect } from 'react';
import { AppState } from 'react-native';
import { useConsulta } from '../../cliente';
import { consultarNotificacoes, NotificacoesContexto } from '../../notificacoes';
import { Tabs } from 'expo-router';
import Ionicons from '@expo/vector-icons/Ionicons';
import { cores } from '../../tema';
import styles from '../../screens/Cliente.styles';

const abas = [
  ['index', 'Início', 'home-outline'],
  ['reservas', 'Reservas', 'calendar-outline'],
  ['favoritos', 'Favoritos', 'heart-outline'],
  ['notificacoes', 'Avisos', 'notifications-outline'],
  ['perfil', 'Perfil', 'person-outline'],
];

export default function ClienteLayout() {
  const notificacoes = useConsulta(consultarNotificacoes);
  const { carregar } = notificacoes;
  const naoLidas = notificacoes.dados.filter(notificacao => !notificacao.lida).length;

  useEffect(() => {
    const assinatura = AppState.addEventListener('change', estado => {
      if (estado === 'active') carregar();
    });
    return () => assinatura.remove();
  }, [carregar]);

  return (
    <NotificacoesContexto.Provider value={notificacoes}>
    <Tabs screenOptions={{
      headerShown: false,
      tabBarActiveTintColor: cores.verdeClaro,
      tabBarInactiveTintColor: '#b6c8cf',
      tabBarStyle: styles.tabBar,
    }}>
      {abas.map(([name, title, icon]) => (
        <Tabs.Screen key={name} name={name} options={{
          title,
          tabBarBadge: name === 'notificacoes' && naoLidas ? naoLidas : undefined,
          tabBarIcon: ({ color, size }) => <Ionicons name={icon} size={size} color={color} />,
        }} />
      ))}
    </Tabs>
    </NotificacoesContexto.Provider>
  );
}
