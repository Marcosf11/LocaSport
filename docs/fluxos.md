# Da consulta ao estorno

[Início](../README.md) · [Operação](operacao.md) · [Código da API](../Sistema/LocaSport/LocaSport/src/main/java/com/locasport/LocaSport/)

As rotas abaixo são relativas à API. O painel acrescenta o prefixo do proxy. Para contratos temporários, consulte o [guia de migração de rotas](../Sistema/LocaSport/LocaSport/ROTAS-LEGADAS.md).

## Identidade e sessão

O cadastro de cliente usa `POST /api/usuarios`. O servidor usa BCrypt para senhas. O `ProtecaoDadosService` cifra o CPF com AES-GCM e mantém um índice HMAC-SHA256 para busca por igualdade. O login limita tentativas e pode bloquear a conta por 15 minutos.

| Canal | Como a sessão funciona |
| --- | --- |
| App | `POST /auth/login` com CPF e senha devolve JWT Bearer. O [cliente](../Sistema/LocaSport/mobile/src/auth.js) usa SecureStore no dispositivo e memória na versão web. |
| Painel | `GET /auth/csrf` fornece o token enviado em `X-CSRF-TOKEN` no `POST /auth/web/login` e em escritas com cookie. A sessão usa cookie seguro HttpOnly. `GET /auth/me` consulta a sessão. |

O filtro `UsuarioAtivoFilter` verifica conta ativa, validade da sessão no cadastro e correspondência entre tipo de token e canal. O servidor restringe operações por perfil e vínculo com o recurso. A saída usa `POST /auth/logout`. Não grave JWT, cookies ou dados pessoais em exemplos e logs de diagnóstico.

## Disponibilidade e reserva

1. O gestor configura quadras, períodos disponíveis e tarifas. A busca de quadras em `GET /quadras/disponiveis` é distinta da gestão de horários em `GET /disponibilidades`.
2. Em `GET /reservas/horarios-disponiveis`, o serviço consulta intervalos e ocupações do dia, desconta bloqueios e considera a duração. A agenda usa `America/Sao_Paulo`. Horários passados e intervalos que viram o dia ficam de fora.
3. A consulta não segura a vaga. Em `POST /reservas`, o serviço bloqueia a linha da quadra na transação e revalida o período, a disponibilidade, bloqueios e conflitos. Assim, duas gravações concorrentes para a mesma quadra passam pela verificação em sequência. Se houver conflito, atualize os horários.
4. O cálculo usa horas inteiras e valores decimais. A reserva guarda os valores da contratação e nasce pendente. Para percentual de taxa positivo, o prazo inicial é de 30 minutos, registrado em UTC. Sem percentual positivo, a criação deixa a expiração vazia. Não há chamada direta a `confirmarReservaSemTaxa` nos controllers inspecionados.
5. A cada minuto, `ReservaExpiracaoScheduler` aciona a verificação de pendências. A rotina de reservas relê o registro sob bloqueio e confere estado e prazo antes de cancelar. O cliente pode avaliar uma reserva confirmada depois do fim do período.

## Pagamento da taxa

A API separa o valor da locação da taxa cobrada na reserva. O orçamento usa `POST /api/pagamentos/orcamento`. As rotas da tabela são relativas a `/api/pagamentos`.

| Meio | Início | Acompanhamento |
| --- | --- | --- |
| Pix | `POST /api/pagamentos` registra a tentativa antes do envio ao Mercado Pago. A resposta da ordem fornece os dados do QR Code. | `GET /reservas/{reservaId}/pix` permite retomar o pagamento. Em caso de resposta perdida, o serviço pode localizar a ordem pela referência da tentativa. |
| Crédito | `POST /cartao` inicia o checkout externo e valida o endereço de retorno do serviço de pagamento para abertura pelo cliente. | `GET /reservas/{reservaId}/cartao` consulta o andamento. O serviço reconhece registros de débito, mas rejeita a abertura de novo checkout nessa modalidade. |

**Idempotência.** O serviço verifica cobranças pendentes e usa `X-Idempotency-Key` nas operações de criação. Cancelamento de cobrança e estorno têm chaves distintas derivadas da ordem. Isso permite repetir a mesma operação após falhas de comunicação. Uma nova tentativa de negócio requer nova verificação do estado local.

**Confirmação.** O Mercado Pago envia eventos a `POST /api/webhooks/mercado-pago` ou ao sufixo `/cartao`. O controller valida assinatura, identificador da requisição e horário, com tolerância de dez minutos. A API consulta a ordem no provedor e verifica identidade, referência, moeda e valor antes de aplicar o resultado. O cliente também pode solicitar processamento em `POST /api/pagamentos/mercado-pago/{orderId}/processar`. Para exibir sucesso, o app verifica pagamento aprovado e reserva confirmada. Voltar do checkout por si só não comprova pagamento.

## Cancelamento e reembolso

1. O titular consulta `GET /reservas/{reservaId}/previa-cancelamento`. A prévia informa permissão, direito a estorno, total pago e pagamentos envolvidos.
2. Para uma reserva elegível, o cliente pode cancelar antes do início. Com **24 horas ou mais** de antecedência, há direito a estorno da taxa paga. Com menos de 24 horas, a regra ordinária prevê retenção.
3. O cliente envia motivo e prévia em `POST /reservas/{reservaId}/cancelamento`. O serviço bloqueia a reserva e recalcula a decisão. Se as condições mudaram, consulte novamente antes de confirmar.
4. Na interdição, o gestor confirma o motivo e a quantidade de reservas futuras afetadas. Se a contagem mudar, a operação retorna conflito. O cancelamento administrativo por interdição registra direito a estorno mesmo com menos de 24 horas de antecedência.
5. Cobrança em aberto pode exigir cancelamento no provedor. Para valor recebido, o serviço distingue estorno, retenção e revisão de divergências. Aprovação tardia exige conferir o instante de aprovação e o histórico da reserva. Uma solicitação de estorno ainda aguarda confirmação externa.
6. `OperacaoPagamentoScheduler` processa a fila com intervalo de 30 segundos após cada execução. Por padrão, há até cinco tentativas, com espera inicial de 60 segundos e teto de uma hora. Investigue casos em revisão antes de repetir uma devolução.

## Notificações

Eventos como confirmação, cancelamento e evolução do estorno alimentam o acompanhamento interno. Cliente e gestor consultam respectivamente `GET /api/cliente/notificacoes` e `GET /api/admin/notificacoes`. Em cada coleção, `PUT /{id}/lida` marca uma entrada e `PUT /lidas` marca em lote. As telas permitem consultar detalhes da reserva. Não há evidência nesses fluxos de entrega por push, SMS ou e-mail.
