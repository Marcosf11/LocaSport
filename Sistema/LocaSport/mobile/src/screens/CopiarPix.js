import { useEffect, useRef, useState } from 'react';
import { Text } from 'react-native';
import * as Clipboard from 'expo-clipboard';
import { controleCopia } from '../pix';
import { Acao } from './Cliente';
import styles from './Cliente.styles';

export default function CopiarPix({ codigo, prazo = Infinity }) {
  const [estado, setEstado] = useState('');
  const controle = useRef(null);

  useEffect(() => {
    const copia = controleCopia(setEstado);
    controle.current = copia;
    return () => copia.parar();
  }, []);

  function copiar() {
    if (!codigo || Date.now() >= prazo) return;
    controle.current?.copiar(() => Clipboard.setStringAsync(codigo, { android: { isSensitive: true } }));
  }

  return <>
    <Acao titulo={estado === 'copiado' ? '✓ Copiado!' : 'Copiar código Pix'}
      icone="copy-outline" destaque onPress={copiar} />
    {estado === 'erro' && <Text accessibilityLiveRegion="polite" style={styles.erro}>
      Não foi possível copiar. Selecione o código para copiá-lo manualmente.
    </Text>}
  </>;
}
