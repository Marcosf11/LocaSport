export function documentoMapa(dados) {
  return `<!doctype html>
<html lang="pt-BR">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css"
 integrity="sha256-p4NxAoJBhIIN+hmNHrzRCf9tD/miZyoHS5obTRR9BMY=" crossorigin="anonymous">
<style>html,body,#mapa{margin:0;height:100%;font-family:system-ui,sans-serif}#mapa{background:#dceeea}#aviso{padding:1rem}</style>
</head>
<body>
<div id="mapa" aria-label="Localização das arenas"><p id="aviso">Carregando mapa…</p></div>
<script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"
 integrity="sha256-20nQCchB9co0qIjJZRGuk2/Z9VM+kNiyxNV1lvTlZBo=" crossorigin="anonymous"></script>
<script>
const aviso = document.getElementById('aviso');
if (!window.L) {
  aviso.textContent = 'Mapa indisponível. Consulte os endereços na lista de quadras.';
} else {
  aviso.remove();
  const arenas = ${dados};
  const mapa = L.map('mapa');
  L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
    maxZoom: 19,
    attribution: '&copy; <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener">OpenStreetMap</a>'
  }).addTo(mapa);
  const pontos = arenas.map(arena => {
    const ponto = [arena.latitude, arena.longitude];
    const popup = document.createElement('div');
    const nome = document.createElement('strong');
    nome.textContent = arena.nome;
    popup.append(nome, document.createElement('br'), arena.endereco || '');
    L.marker(ponto, { title: arena.nome, alt: arena.nome }).bindPopup(popup).addTo(mapa);
    return ponto;
  });
  mapa.fitBounds(pontos, { padding: [25, 25], maxZoom: 15 });
}
</script>
</body></html>`;
}
