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

// O limite vale apenas para leitura do painel. Exportações têm ciclo próprio.
export async function consultarRelatorio(url, caminho, signal) {
  const controle = new AbortController()
  const cancelar = () => controle.abort()
  signal.addEventListener('abort', cancelar, { once: true })
  const prazo = setTimeout(cancelar, 30000)
  try {
    signal.throwIfAborted()
    return await consultarReserva(url, caminho, controle.signal)
  } catch (erro) {
    if (signal.aborted) throw erro
    if (controle.signal.aborted) throw new Error('A consulta demorou mais de 30 segundos. Clique em Atualizar para tentar novamente.', { cause: erro })
    if (erro instanceof TypeError || erro instanceof SyntaxError) {
      throw new Error('Não foi possível obter os dados do relatório. Verifique a conexão e tente novamente.', { cause: erro })
    }
    throw erro
  } finally {
    clearTimeout(prazo)
    signal.removeEventListener('abort', cancelar)
  }
}
