# Operação do CI/CD do LocaSport

O CI usa Java 21 e roda `mvn -B clean verify` em pushes e pull requests para `main` e em execuções manuais. Os relatórios Surefire e Failsafe disponíveis ficam anexados à execução por sete dias. Somente push ou execução manual em `main` com CI bem-sucedida pode publicar e implantar. O job de produção é serializado e confere o HEAD de `main` antes da publicação e novamente antes da primeira alteração no App Service.

Cada imagem é publicada em `marcosfg11/locasport:<commit>` e implantada por digest. A imagem contém o commit, a execução do GitHub Actions e o número da tentativa. O GET público de saúde devolve essa revisão em `X-LocaSport-Revision`. A confirmação exige HTTP 200, JSON com `status=UP` e a revisão exata da imagem candidata, inclusive em reexecuções do mesmo commit. O Spring Boot inclui a conectividade do datasource no resultado agregado. Detalhes e componentes ficam ocultos.

## Atualização e retorno da imagem

O script lê `linuxFxVersion` antes de qualquer alteração no App Service. A imagem anterior deve pertencer ao repositório esperado e estar identificada por digest ou tag SHA. Se o ambiente ainda estiver apontado para uma tag mutável como `latest`, confirme a identidade da versão em operação e fixe uma referência recuperável em uma intervenção aprovada antes de usar o workflow. Para tags SHA já implantadas, a recuperação pressupõe que elas não foram sobrescritas.

O script mantém `PAGAMENTOS_SIMULACAO_INTERNA_HABILITADA=false` e `SPRING_FLYWAY_ENABLED=false`. Uma falha na alteração, no reinício ou na verificação aciona a restauração de `linuxFxVersion`, seguida de uma nova inicialização e verificação. Se o Actuator já estava acessível, a restauração exige `UP` e a mesma revisão observada antes da atualização, quando a versão publicava essa revisão. Para uma versão anterior que retornava 401, 403 ou 404 no Actuator e respondia na raiz, a restauração confirma a referência no Azure, reinicia a aplicação e verifica o mesmo comportamento e a resposta `LocaSport/online` na raiz. Esse sinal legado confirma a resposta da aplicação, com cobertura limitada para o banco. O retorno pode causar indisponibilidade breve e o job continua com falha mesmo quando a imagem anterior volta a responder. Cancelamento forçado do job e intervenção concorrente fora do workflow exigem conferir manualmente a referência e os logs do App Service.

## Migrações Flyway na Azure

O schema existente já está registrado na versão 1. O arquivo `B1` serve à criação de bancos vazios e permanece versionado. A aplicação inicia com Hibernate em `validate` e Flyway desabilitado em produção.

1. Antes da atualização da imagem, valide a migração em cópia restaurada da produção, confirme a recuperação por backup ou ponto no tempo e verifique a compatibilidade do schema resultante com a imagem anterior durante a janela de retorno.
2. Em host autorizado com rota para o MySQL da Azure, use uma identidade de migração separada, restrita ao schema e aos privilégios que a migração aprovada exige. Configure `FLYWAY_URL` com o schema alvo, TLS com `sslMode=VERIFY_IDENTITY` e a CA confiável. Injete `FLYWAY_USER` e `FLYWAY_PASSWORD` pelo cofre. Confirme servidor, schema e histórico antes de rodar os comandos.
3. No diretório do backend, execute os comandos abaixo separadamente, pare em caso de falha e confira se as migrações pendentes correspondem ao release aprovado antes de executar `migrate`.

   ```bash
   export FLYWAY_LOCATIONS=filesystem:src/main/resources/db/migration
   export FLYWAY_BASELINE_ON_MIGRATE=false
   export FLYWAY_CLEAN_DISABLED=true
   export FLYWAY_CREATE_SCHEMAS=false

   mvn -B org.flywaydb:flyway-maven-plugin:12.4.0:info
   mvn -B -Dflyway.ignoreMigrationPatterns='*:pending' org.flywaydb:flyway-maven-plugin:12.4.0:validate
   mvn -B org.flywaydb:flyway-maven-plugin:12.4.0:migrate
   mvn -B org.flywaydb:flyway-maven-plugin:12.4.0:validate
   ```

4. A primeira validação permite migrações pendentes aprovadas. A validação final usa a configuração normal. Confira o histórico e prossiga para o deploy somente depois da validação. O rollback automatizado é de imagem. Para uma migração incompatível, planeje alterações compatíveis em etapas ou um procedimento de recuperação coordenado, com avaliação das escritas ocorridas após a migração.

O workflow atual não consulta pendências no MySQL. Em um release com migração, coordene a execução manual antes de disponibilizar o commit para o deploy em `main`. Para automatizar esse passo, falta confirmar um executor com rota e DNS autorizados até o MySQL, a cadeia TLS e a identidade de migração de menor privilégio e seus segredos em ambiente protegido por aprovação. O login Azure atual autoriza operações do App Service e não comprova acesso ao MySQL. Depois de validar essas condições, o passo de migração deve ficar no fluxo serializado, após a CI e antes da atualização da imagem. A automação não deve abrir firewall nem executar `baseline`, `clean` ou `repair`.
