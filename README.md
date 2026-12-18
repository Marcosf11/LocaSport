# LocaSport

O LocaSport conecta quem procura uma quadra esportiva a quem administra arenas. O cliente consulta horários, reserva pelo celular e acompanha o pagamento da taxa. O gestor organiza a oferta de horários e acompanha a ocupação no painel web. Os dois consultam a mesma agenda, reduzindo o risco de aceitar reservas sobrepostas.

Projeto acadêmico de Sistemas de Informação da Universidade de Uberaba (Uniube).

## O que já funciona no código

| Aplicativo do cliente | Painel administrativo |
| --- | --- |
| Cadastro, login e edição da conta | Login e visão geral com indicadores |
| Busca em lista ou mapa, favoritos e avaliações | Gestão de arenas, quadras, fotos e tarifas |
| Consulta de horários, reserva e pagamento da taxa por Pix ou crédito | Disponibilidade, bloqueios, interdição e agenda |
| Histórico, cancelamento e acompanhamento de estorno | Detalhes de reservas e relatórios com dados financeiros |
| Notificações e marcação de leitura | Central de notificações |

## Arquitetura

O painel envia chamadas por `/backend` ao proxy da mesma origem. O aplicativo acessa diretamente a API REST. No servidor, controllers recebem as requisições, serviços aplicam as regras de negócio e repositórios acessam o MySQL. A API integra fotos ao Azure Blob Storage e pagamentos ao Mercado Pago. Tarefas periódicas tratam expirações e operações financeiras pendentes.

| Componente | Tecnologias |
| --- | --- |
| [API](Sistema/LocaSport/LocaSport/pom.xml) | Java 21, Spring Boot 4.1.3, MVC, Security, JWT, Data JPA, Hibernate, Maven |
| [Painel](Sistema/LocaSport/LocaSport/frontend/package.json) | React 19, JavaScript, Vite 8, Express 5, Leaflet, ExcelJS e jsPDF |
| [Aplicativo](Sistema/LocaSport/mobile/package.json) | React Native 0.88, Expo 58, Expo Router, SecureStore e WebView |
| [Persistência](Sistema/LocaSport/LocaSport/src/main/resources/db/migration/) | MySQL 8.4, InnoDB e Flyway |

## Execução local

Use JDK 21, Node.js 22 atualizado com npm e MySQL 8.4. Os exemplos usam PowerShell em três terminais separados, cada um iniciado na raiz do repositório.

**Isole o ambiente antes de iniciar.** A configuração padrão da API aponta para um banco remoto e o app tem uma URL remota de fallback. Use terminais sem variáveis de produção, inclusive substituições de datasource e arquivos locais do Expo. Não use dados pessoais reais.

### 1. API e banco

Prepare no MySQL local um schema vazio chamado `locasport_flyway_teste` e uma conta local com permissões para tabelas, índices, triggers e leitura/escrita nesse schema. Ajuste os valores fictícios abaixo. A primeira inicialização com este perfil aplica as migrations.

```powershell
Set-Location Sistema/LocaSport/LocaSport
$env:SPRING_PROFILES_ACTIVE = 'flyway-local'
$env:LOCASPORT_FLYWAY_MYSQL_PORT = '3306'
$env:LOCASPORT_FLYWAY_MYSQL_USER = 'dev_exemplo'
$env:LOCASPORT_FLYWAY_MYSQL_PASSWORD = 'substitua-localmente'
$env:LOCASPORT_DOCUMENTACAO = 'false'
$env:PAGAMENTOS_SIMULACAO_INTERNA_HABILITADA = 'false'

function New-LocaSportKey {
    $bytes = New-Object byte[] 32
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    [Convert]::ToBase64String($bytes)
}
$env:JWT_SECRET = New-LocaSportKey
$env:CPF_ENCRYPTION_KEY = New-LocaSportKey
$env:CPF_HMAC_KEY = New-LocaSportKey
.\mvnw.cmd spring-boot:run
```

Gere as chaves uma vez por ambiente e guarde-as fora do Git. Para reutilizar o banco, restaure as mesmas chaves no terminal em vez de gerá-las novamente. Trocar as chaves do CPF afeta leitura e busca dos cadastros. Confira `http://localhost:8080/actuator/health` após a inicialização.

O [perfil local](Sistema/LocaSport/LocaSport/src/main/resources/application-flyway-local.properties) usa a porta 33385 se omitida, configura armazenamento de desenvolvimento e deixa credenciais de pagamento vazias. Fotos e cobranças dependem de serviços adicionais. Veja [configuração e operação](docs/operacao.md) para acesso administrativo e integrações.

### 2. Painel

```powershell
Set-Location Sistema/LocaSport/LocaSport/frontend
$env:BACKEND_URL = 'http://localhost:8080'
npm ci
npm run dev
```

Abra a origem indicada pelo Vite, normalmente `http://localhost:5173`. Use localhost para o desenvolvimento com cookies seguros. Em outra origem, confira HTTPS e `APP_CORS_ALLOWED_ORIGINS`.

### 3. Aplicativo

```powershell
Set-Location Sistema/LocaSport/mobile
$env:EXPO_PUBLIC_API_URL = 'http://10.0.2.2:8080'
npm ci
npm start
```

O exemplo usa o emulador Android padrão. Com o emulador aberto, pressione **a** no Expo. Em aparelho físico, informe uma origem da API de desenvolvimento acessível pelo dispositivo. Nunca coloque segredos em variáveis `EXPO_PUBLIC_*`.

## Testes e verificações

Execute no diretório indicado, após instalar as dependências de cada cliente com `npm ci`.

| Diretório relativo a `Sistema/LocaSport/` | Comandos | Escopo |
| --- | --- | --- |
| `LocaSport` | `.\mvnw.cmd test` ou `.\mvnw.cmd clean verify` | JUnit e Mockito, incluindo reservas, segurança, pagamentos e cancelamento |
| `LocaSport/frontend` | `npm test`, `npm run lint`, `npm run build` | Test runner do Node, ESLint e build Vite |
| `mobile` | `npm run lint`, `npm run typecheck` | Análise estática. Não há script de testes no manifesto |

As suítes MySQL exigem ativação explícita e bancos descartáveis. Leia os [cuidados com testes isolados](docs/operacao.md) antes de habilitá-las.

## Estado do projeto

- **Implementado** — fluxos da tabela inicial, detalhados em [regras e decisões técnicas](docs/fluxos.md). A presença no código não certifica o ambiente implantado.
- **Em transição** — coexistência de contratos novos e [rotas legadas](Sistema/LocaSport/LocaSport/ROTAS-LEGADAS.md) durante a migração dos consumidores.
- **Planejado** — retirar rotas temporárias após validar os consumidores e automatizar migrations quando houver acesso seguro ao banco pelo executor da CI. Hoje a etapa de produção é manual. Veja [implantação e divergências documentais](docs/operacao.md).

## Capturas de tela

Espaço reservado para imagens futuras com dados fictícios.

- **Painel** — visão geral e agenda por quadra.
- **Aplicativo** — busca no mapa, escolha de horário e histórico de reservas.
