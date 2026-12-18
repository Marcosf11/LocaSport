# Ambiente, banco e implantação

[Início e execução local](../README.md) · [Fluxos](fluxos.md) · [Guia operacional de CI/CD](../.github/locasport-operacao.md)

## Configuração por ambiente

Use variáveis do processo ou um cofre de segredos. Os comandos do README configuram o processo local. Não há necessidade de criar um arquivo de credenciais no repositório.

| Variáveis | Uso e cuidados |
| --- | --- |
| `LOCASPORT_FLYWAY_MYSQL_USER`, `LOCASPORT_FLYWAY_MYSQL_PASSWORD`, `LOCASPORT_FLYWAY_MYSQL_PORT` | Perfil exclusivo de desenvolvimento `flyway-local`. Verifique o destino efetivo antes de iniciar. |
| `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `DB_PASSWORD` | Fora do perfil local, revise URL, usuário e senha em conjunto. Alterar somente a senha mantém o destino configurado. |
| `JWT_SECRET`, `CPF_ENCRYPTION_KEY`, `CPF_HMAC_KEY` | Três chaves independentes de 32 bytes cada, codificadas em Base64. Planeje a migração dos dados antes de trocar chaves de CPF. |
| `LOCASPORT_BOOTSTRAP_SUPERADMIN` | Desativado por padrão. Para provisionar a primeira conta SuperAdmin, habilite uma única vez com `true` e forneça `SUPERADMIN_INICIAL_NOME`, `SUPERADMIN_INICIAL_EMAIL`, `SUPERADMIN_INICIAL_CPF` e `SUPERADMIN_INICIAL_SENHA` pelo ambiente. Use dados sintéticos válidos em desenvolvimento. Desative e remova os valores após o uso. |
| `AZURE_STORAGE_CONNECTION_STRING` | Conexão para fotos. O perfil local usa `UseDevelopmentStorage=true` e requer armazenamento compatível para testar uploads. |
| `MERCADO_PAGO_ACCESS_TOKEN`, `MERCADO_PAGO_WEBHOOK_SECRET` | Credenciais de API e validação de eventos Pix. |
| `MERCADO_PAGO_CARTAO_ACCESS_TOKEN`, `MERCADO_PAGO_CARTAO_WEBHOOK_SECRET` | Par separado para cartão. Use apenas contas e credenciais de teste em desenvolvimento. |
| `PAGAMENTOS_SIMULACAO_INTERNA_HABILITADA`, `LOCASPORT_DOCUMENTACAO` | Mantenha ambas em `false` para o cenário básico. A primeira controla simulação interna e a segunda habilita documentação OpenAPI e Swagger UI quando verdadeira. |

## Administração da plataforma

A opção anterior de criação do primeiro administrador foi substituída. A inicialização verifica a existência de um SuperAdmin e nunca promove contas existentes. O acesso global usa o login web. Em **Administradores**, o SuperAdmin cadastra e gerencia as contas dos responsáveis. A desativação revoga as sessões e mantém os vínculos para uma eventual reativação.

Em **Vínculos e suspensões**, escolha um administrador ativo por arena. A transferência muda o acesso ao histórico da arena. Suspender uma arena ou marcar uma quadra como inativa impede novas reservas e preserva as existentes. A interdição continua sujeita à confirmação dos cancelamentos. A tela **Pagamentos** é de consulta e filtra por data de criação em UTC.

## Testes isolados

O perfil Flyway não redireciona as conexões JDBC fixas dos testes. As suítes condicionais usam `@EnabledIfEnvironmentVariable`. Antes de ativá-las, inspecione a inicialização e limpeza de cada classe em [src/test](../Sistema/LocaSport/LocaSport/src/test/). Reserve instâncias descartáveis, sem dados compartilhados ou encaminhamento para ambientes reais.

| Flag com valor `true` | Porta local | Schema |
| --- | --- | --- |
| `LOCASPORT_MYSQL_P052_ISOLADO` | 33382 | `locasport_p052_teste` |
| `LOCASPORT_MYSQL_P17_ISOLADO` | 33388 | `locasport_p17_teste` |
| `LOCASPORT_MYSQL_P21_ISOLADO` | 33388 | `locasport_p21_teste` |
| `LOCASPORT_MYSQL_P241_ISOLADO` | 33388 | `locasport_p241_teste` |
| `LOCASPORT_MYSQL_P243_ISOLADO` | 33388 | `locasport_p243_teste` |
| `LOCASPORT_MYSQL_P25_ISOLADO` | 33388 | `locasport_p25_teste` |

No diretório da API, defina apenas a flag da suíte preparada, execute `.\mvnw.cmd test` e remova a flag da sessão. Confira os testes ignorados nos relatórios do Maven antes de declarar cobertura de integração.

## Evolução do schema

| Migration | Finalidade | Cuidados |
| --- | --- | --- |
| [B1](../Sistema/LocaSport/LocaSport/src/main/resources/db/migration/B1__baseline_locasport.sql) | Estrutura inicial para banco vazio, com tabelas, relacionamentos e estados de referência. | O guia operacional registra a versão 1 no ambiente existente. Confirme o histórico real antes de decidir o que está pendente. Não reaplique B1 sobre tabelas existentes. |
| [V2](../Sistema/LocaSport/LocaSport/src/main/resources/db/migration/V2__corrigir_triggers_usuario.sql) | Recria os triggers de inclusão, alteração e exclusão de usuário que registram dados em `auditoria_bd`. | Suspenda escritas em `usuario` durante a troca. O DDL faz commit implícito. Confira os três triggers antes de liberar escritas e restrinja acesso aos registros de auditoria. |
| [V3](../Sistema/LocaSport/LocaSport/src/main/resources/db/migration/V3__indices_desempenho.sql) | Cria índices compostos para agenda e logs e remove dois índices simples redundantes. | Confira nomes e ordem das colunas no ambiente alvo, espaço e janela para DDL. Avalie os planos com `EXPLAIN` em uma cópia representativa. |

### Por que esses índices

A agenda filtra por quadra e data e percorre horários de início. O índice de `reserva(quadra_id, data, hora_inicio)` segue essa ordem. Para o histórico, `log_reserva(reserva_id, acao)` permite procurar ações de uma reserva. Ambos começam pela chave estrangeira e podem sustentar a respectiva restrição. A V3 cria os substitutos antes de remover índices antigos. Em `log_pagamento(acao, pagamento_id)`, a consulta começa pela ação e o identificador vem em segundo. Por isso o índice simples de pagamento permanece. O painel também dispõe de consultas separadas para página e resumo de relatório. Não há estimativa de ganho sem medição.

### Procedimento de produção

1. Mantenha Flyway desativado na aplicação, Hibernate em `validate`, baseline automático desligado e limpeza bloqueada. A validação do Hibernate não substitui a do histórico Flyway.
2. Antes da publicação, confira backup recuperável e ensaie a sequência em cópia isolada. Use identidade de migração separada, TLS com verificação de identidade e acesso limitado ao schema.
3. Siga os comandos do [guia operacional](../.github/locasport-operacao.md) em host autorizado. Confira `info`, valide o histórico admitindo apenas pendências previstas, aplique `migrate` e valide novamente sem ignorar pendências.
4. Se houver falha parcial, interrompa a publicação e inspecione o schema e o histórico. Não edite arquivos já aplicados nem execute automaticamente `baseline`, `clean` ou `repair`. Restaurar a imagem da API não desfaz DDL.

## Implantação

- O [workflow da API](../.github/workflows/deploy.yml) verifica o projeto com Maven e publica a aplicação em contêiner Docker no Azure App Service. A operação verifica a revisão e a saúde da aplicação e prevê retorno à imagem anterior em caso de falha. O Actuator expõe saúde sem detalhes públicos do banco.
- O [workflow do painel](../.github/workflows/deploy-frontend.yml) usa Node 22, instalação reproduzível, lint, build e testes. No App Service, Express serve o build e encaminha `/backend` para a origem HTTPS definida em `BACKEND_URL`. Consulte o [guia do painel](../Sistema/LocaSport/LocaSport/frontend/P2-2-AZURE.md) para a primeira transição.
- O app Expo acessa a API pela URL pública configurada no cliente. Os dois workflows acima não distribuem o aplicativo. MySQL persiste os dados e Blob Storage recebe imagens. Credenciais do provedor ficam no servidor.
- A publicação da API não verifica migrations pendentes. Coordene a etapa manual antes de liberar a revisão para deploy. A automação depende de executor autorizado, conectividade, certificados e identidade de migração.

## Divergências encontradas na revisão P2-7

- O README anterior garantia pagamentos exclusivamente de teste. As credenciais são configuráveis e desligar a simulação interna não garante sandbox.
- O [README do frontend](../Sistema/LocaSport/LocaSport/frontend/README.md) ainda descreve o modelo React/Vite. Use o README principal e o guia de publicação para o proxy e o Express.
- O [guia mobile](../Sistema/LocaSport/mobile/AGENTS.md) cita arquivos TypeScript de rotas. As [telas atuais](../Sistema/LocaSport/mobile/src/app/) usam JavaScript. O script de verificação de tipos não comprova testes funcionais.
- O enum de cartão contém débito, mas a abertura de checkout aceita apenas crédito. A confirmação sem taxa merece validação de ponta a ponta antes de ser anunciada como funcionalidade.
