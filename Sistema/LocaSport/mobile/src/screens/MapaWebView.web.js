import styles from './InicioScreen.styles';

export default function MapaWebView({ html }) {
  return <iframe title="Mapa das arenas" srcDoc={html} sandbox="allow-scripts allow-popups allow-popups-to-escape-sandbox"
    style={styles.iframe} />;
}
