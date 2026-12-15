export const rotaProxy = '^/backend(?:/|$)'

export function destinoApi(valor) {
  let destino
  try {
    destino = new URL(valor)
  } catch {
    throw new Error('Configure BACKEND_URL com a origem da API.')
  }
  const local = ['localhost', '127.0.0.1', '[::1]'].includes(destino.hostname)
  if ((destino.protocol !== 'https:' && !(local && destino.protocol === 'http:'))
    || destino.username || destino.password || destino.pathname !== '/' || destino.search || destino.hash) {
    throw new Error('BACKEND_URL deve ser uma origem HTTPS ou um endereço HTTP de loopback.')
  }
  return destino.origin
}

export function caminhoApi(caminho) {
  return caminho.replace(/^\/backend(?=\/|$)/, '') || '/'
}

export function removerCabecalhosCliente(proxyReq) {
  for (const nome of ['authorization', 'forwarded', 'x-forwarded-for', 'x-forwarded-host', 'x-forwarded-port', 'x-forwarded-proto']) {
    proxyReq.removeHeader(nome)
  }
}
