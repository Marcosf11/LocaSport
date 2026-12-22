export async function solicitarBloqueio(requisicao, pedido, reservas) {
    const resposta = await requisicao('/backend/bloqueios', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(reservas ? { ...pedido, confirmarCancelamento: true, reservas } : pedido)
    })
    if (resposta.status === 403) return { erro: 'Você não tem permissão para bloquear esta quadra.' }
    if (resposta.status === 401) return { erro: 'Sua sessão expirou. Entre novamente.' }
    const dados = await resposta.json().catch(() => null)
    if (resposta.status === 409) {
        if (Array.isArray(dados?.reservas) && dados.reservas.length) {
            return { impacto: { pedido, reservas: dados.reservas, mudou: Boolean(reservas) } }
        }
        return { erro: 'A agenda mudou. Confira o período e solicite o bloqueio novamente.' }
    }
    if (resposta.status === 400 && typeof dados?.detail === 'string') return { erro: dados.detail }
    if (resposta.status !== 201) {
        return { erro: 'Não foi possível concluir o bloqueio. Atualize a agenda e tente novamente.' }
    }
    if (!reservas) return { sucesso: 'Bloqueio cadastrado com sucesso!' }
    const mensagens = [
        'Horário bloqueado. Reservas canceladas: ' + (dados?.canceladas ?? reservas.length) + '.',
        'Notificações registradas.'
    ]
    const p = dados?.pendencias
    if (!p) mensagens.push('Consulte as pendências financeiras no painel.')
    if (p?.estornosSolicitados) mensagens.push('Estornos aguardando confirmação: ' + p.estornosSolicitados + '.')
    if (p?.cobrancasEmCancelamento) mensagens.push('Cobranças em cancelamento: ' + p.cobrancasEmCancelamento + '.')
    if (p?.revisoes) mensagens.push('Pagamentos que precisam de revisão: ' + p.revisoes + '.')
    return { sucesso: mensagens.join(' ') }
}
