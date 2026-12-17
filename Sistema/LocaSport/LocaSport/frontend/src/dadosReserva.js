import { requisicaoApi } from './auth'
export const moedaReserva = valor => valor == null ? '—' : Number(valor).toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })
export const dataReserva = valor => valor ? String(valor).slice(0, 10).split('-').reverse().join('/') : '—'
export const horaReserva = valor => valor ? String(valor).slice(0, 5) : '—'

const formas = { PIX: 'Pix', CARTAO_CREDITO: 'Cartão de crédito', CARTAO_DEBITO: 'Cartão de débito' }
export const formaPagamento = valor => formas[valor?.toUpperCase()] ?? valor

export async function consultarReserva(url, caminho, signal) {
  const resposta = await requisicaoApi(url + caminho, {
    signal, cache: 'no-store'
  })
  if (resposta.status === 422 && caminho.includes('exportar=true')) {
    if (caminho.includes('/dashboard/proximas')) {
      throw new Error('O CSV ultrapassa o limite de próximas reservas. Use PDF ou Excel com filtros mais restritos.')
    }
    const problema = await resposta.json().catch(() => null)
    throw new Error(problema?.detail || 'Limite de exportação excedido. Restrinja o período ou os filtros.')
  }
  if (!resposta.ok) throw new Error('Não foi possível consultar os dados. Verifique sua sessão e tente novamente.')
  return resposta.json()
}

