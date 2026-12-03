export const moedaReserva = valor => valor == null ? '—' : Number(valor).toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })
export const dataReserva = valor => valor ? String(valor).slice(0, 10).split('-').reverse().join('/') : '—'
export const horaReserva = valor => valor ? String(valor).slice(0, 5) : '—'

const formas = { PIX: 'Pix', CARTAO_CREDITO: 'Cartão de crédito', CARTAO_DEBITO: 'Cartão de débito' }
export const formaPagamento = valor => formas[valor?.toUpperCase()] ?? valor

export async function consultarReserva(url, caminho, signal) {
  const resposta = await fetch(url + caminho, {
    signal, cache: 'no-store', headers: { Authorization: `Bearer ${localStorage.getItem('token')}` }
  })
  if (!resposta.ok) throw new Error('Não foi possível consultar os dados. Verifique sua sessão e tente novamente.')
  return resposta.json()
}

