export async function consultarQuadrasArena(url, arenaId, token, signal) {
    const resposta = await fetch(`${url}/quadras/arena/${arenaId}`, {
        headers: { Authorization: `Bearer ${token}` },
        signal
    })
    if (!resposta.ok) throw new Error('Não foi possível carregar as quadras da arena.')
    return resposta.json()
}
