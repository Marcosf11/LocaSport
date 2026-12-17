export function caminhoPainel(aba, pagina, tamanho, filtros, busca) {
  const parametros = new URLSearchParams({ aba, pagina, tamanho })
  for (const [campo, valor] of Object.entries(filtros)) {
    if (valor) parametros.set(campo, valor)
  }
  if (busca.trim()) parametros.set('busca', busca.trim())
  return '/reservas/painel/lista?' + parametros
}

export function validarExportacao(dados) {
  const registros = dados?.registros
  if (!Array.isArray(registros) || registros.length !== Number(dados.indicadores?.total) ||
      registros.some(r => r.id == null) || new Set(registros.map(r => r.id)).size !== registros.length) {
    throw new Error('O relatório está incompleto. Atualize os dados e tente novamente.')
  }
  if (registros.length > dados.limiteExportacao) {
    throw new Error('Limite de exportação excedido. Restrinja o período ou os filtros.')
  }
}

export function consultaRelatorio(filtros, versao, pagina, crescente) {
  const parametros = new URLSearchParams({ versao })
  for (const [nome, valor] of Object.entries(filtros)) {
    if (valor.trim()) parametros.set(nome, valor.trim())
  }
  const chave = parametros.toString()
  parametros.set('pagina', pagina)
  parametros.set('crescente', crescente)
  const base = '/reservas/painel/relatorio'
  return { chave, completo: base + '?' + parametros, pagina: base + '/pagina?' + parametros }
}
