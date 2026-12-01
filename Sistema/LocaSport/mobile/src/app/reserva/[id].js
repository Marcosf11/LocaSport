import { useLocalSearchParams } from 'expo-router';
import DetalhesReservaScreen from '../../screens/DetalhesReservaScreen';

export default function DetalhesMinhaReserva() {
  const { id } = useLocalSearchParams();
  return <DetalhesReservaScreen key={id} id={id} />;
}

