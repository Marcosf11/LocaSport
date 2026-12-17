# Migração de rotas do LocaSport — P2-3.3

Os caminhos abaixo são relativos à API. O painel mantém o prefixo do proxy `/backend`.
Atualize o backend antes dos clientes. Durante a transição, as duas versões exigem
a mesma autenticação, perfil e titularidade. Nenhuma data de remoção foi definida.

| Rota temporária | Rota preferencial | Contrato |
| --- | --- | --- |
| `POST /tarifas/usuario/{usuarioId}` | `POST /tarifas` | Mesmo corpo, resposta 201 |
| `PUT /tarifas/{id}/usuario/{usuarioId}` | `PUT /tarifas/{id}` | Mesmo corpo, resposta 200 |
| `DELETE /tarifas/{id}/usuario/{usuarioId}` | `DELETE /tarifas/{id}` | Sem corpo, resposta 204 |
| `GET /disponiveis` | `GET /disponibilidades` | Mesma lista de horários disponíveis das arenas do administrador |
| `GET /reservas/dashboard/semana` | `GET /reservas/dashboard/semana/por-dia` | Pares posicionais no legado e objetos no contrato novo |
| `DELETE /reservas/{reservaId}` | `POST /reservas/{reservaId}/cancelamento` | Mesmo corpo de confirmação, resposta 204 |

Nas tarifas, o servidor ignora o `usuarioId` legado e identifica o responsável pelo JWT.
As operações de faixas continuam em `/quadras/{quadraId}/faixas`. O identificador
da quadra delimita o recurso e permanece necessário. A consulta do aplicativo
`GET /quadras/disponiveis` permanece independente da listagem administrativa.

## Resumo semanal

O painel passa de `[["2030-01-07",3]]` para `[{"data":"2030-01-07","quantidade":3}]`.
A semana vai de segunda a domingo no fuso das arenas. O resultado continua ordenado
por data, sem reservas canceladas. O painel completa com zero os dias ausentes.

## Cancelamento

Consulte `GET /reservas/{reservaId}/previa-cancelamento` e envie o motivo e a
prévia confirmada pelo cliente no corpo JSON do POST. Em caso de 409, consulte
novamente a prévia e solicite nova confirmação. Evite repetir a operação automaticamente.

## Retirada

Antes de remover cada rota, confirme que os clientes em suporte foram migrados
e verifique o uso dos caminhos antigos nos registros de acesso. Mantenha o DELETE
com corpo enquanto houver APKs suportados que dependam dele. Remova os testes
dos aliases somente junto com as rotas correspondentes.
