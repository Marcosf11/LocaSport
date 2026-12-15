import { requisicaoApi } from './auth'
export async function consultarQuadrasArena(url, arenaId, signal) {
    const resposta = await requisicaoApi(`${url}/quadras/arena/${arenaId}`, {
        signal
    })
    if (!resposta.ok) throw new Error('Não foi possível carregar as quadras da arena.')
    return resposta.json()
}
