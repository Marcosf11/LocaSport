import { WebView } from 'react-native-webview';

export default function MapaWebView({ html, baseUrl, abrirLink }) {
  return <WebView source={{ html, baseUrl }} originWhitelist={['*']}
    applicationNameForUserAgent="LocaSport"
    onShouldStartLoadWithRequest={({ url }) => {
      if (url === 'about:blank' || url === baseUrl || url === baseUrl + '/') return true;
      abrirLink(url);
      return false;
    }}
    onOpenWindow={({ nativeEvent }) => abrirLink(nativeEvent.targetUrl)} />;
}
