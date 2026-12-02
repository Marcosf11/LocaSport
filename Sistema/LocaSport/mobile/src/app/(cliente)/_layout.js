import { Tabs } from 'expo-router';
import { View } from 'react-native';
import Ionicons from '@expo/vector-icons/Ionicons';
import { cores } from '../../tema';
import styles from '../../screens/Cliente.styles';

const abas = [
  ['index', 'Início', 'home-outline'],
  ['reservas', 'Reservas', 'calendar-outline'],
  ['favoritos', 'Favoritos', 'heart-outline'],
  ['perfil', 'Perfil', 'person-outline'],
];

export default function ClienteLayout() {
  return (
    <Tabs screenOptions={{
      headerShown: false,
      tabBarActiveTintColor: cores.verdeClaro,
      tabBarInactiveTintColor: '#b6c8cf',
      tabBarStyle: styles.tabBar,
    }}>
      {abas.map(([name, title, icon]) => (
        <Tabs.Screen key={name} name={name} options={{
          title,
          tabBarIcon: ({ color, size, focused }) => <View style={[styles.tabIcone, focused && styles.tabIconeAtivo]}>
            <Ionicons name={icon} size={size - 2} color={color} />
          </View>,
        }} />
      ))}
    </Tabs>
  );
}
