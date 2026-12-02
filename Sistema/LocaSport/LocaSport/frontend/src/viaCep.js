export async function consultarCep(cep, signal) {
  const resposta = await fetch('https://viacep.com.br/ws/' + cep + '/json/', { signal })
  if (!resposta.ok) throw new Error('Não foi possível consultar o CEP.')
  const dados = await resposta.json()
  if (dados.erro) throw new Error('CEP não encontrado. Verifique os números informados.')
  return dados
}
