# Publicação do frontend web no App Service existente

1. Publique primeiro o backend com os endpoints de sessão. Mantenha o endereço direto da API para o aplicativo e o webhook.
2. No App Service do frontend, use uma versão LTS do Node compatível com o projeto. Configure **Startup Command** como `npm start`, habilite **HTTPS Only** e defina `BACKEND_URL` com a origem HTTPS real do Spring Boot, sem caminho. O servidor escuta na porta que o App Service fornece em `PORT`.
3. Confirme que a origem HTTPS do frontend consta em `APP_CORS_ALLOWED_ORIGINS` no backend. O proxy encaminha o cabeçalho `Origin` para que o Spring aplique a configuração existente. CORS com credenciais continua desabilitado.
4. Habilite `SCM_DO_BUILD_DURING_DEPLOYMENT=true` para o App Service compilar o projeto no Linux pelo Oryx. Empacote o conteúdo do frontend com `package-lock.json`, `server.js`, `proxy-config.js`, `vite.config.js`, `index.html`, `src/` e `public/` na raiz do ZIP. Exclua `node_modules`, arquivos de ambiente e o ZIP legado.

Validação local a partir deste diretório:

```powershell
npm.cmd ci
npm.cmd run build
npm.cmd test
$env:BACKEND_URL = 'http://localhost:8080'
npm.cmd run dev
# Para validar o Express com o build compilado, encerre o Vite antes:
npm.cmd start
```

O cookie exige HTTPS. Use `localhost` no desenvolvimento se o navegador oferecer a exceção de loopback para cookies Secure, ou configure HTTPS local com um certificado confiável.

Quando a publicação for autorizada, o comando de envio para o recurso existente é:

```powershell
$pacote = Join-Path $env:TEMP ('locasport-web-' + [guid]::NewGuid() + '.zip')
Compress-Archive -Path package.json,package-lock.json,server.js,proxy-config.js,vite.config.js,index.html,src,public -DestinationPath $pacote
az webapp deployment source config-zip --resource-group 'locasport-admin_group' --name 'locasport-admin' --src $pacote --timeout 600
```

Após publicar, confira login, atualização da página, upload e logout pelo endereço do frontend. Confirme o comportamento do limite de login em múltiplas conexões, pois o endereço remoto que chega ao backend pode ser compartilhado pelo proxy.

## Primeira transição para o workflow do frontend

O workflow `deploy-frontend.yml` publica em `locasport-admin` no grupo
`locasport-admin_group`. Reutiliza os quatro segredos `AZURE_*` do backend e
exige que a identidade possa ler o recurso e sua configuração, listar suas
permissões efetivas e executar `Microsoft.Web/sites/publish/action` nesse App
Service. Conceda acesso no escopo do recurso se a identidade ainda estiver
limitada ao backend.

1. Antes da primeira publicação, confirme que o backend já oferece `/auth/csrf`.
   Guarde o pacote web anterior, o runtime e o comando de inicialização atuais.
2. Reserve uma janela de manutenção. Configure o runtime Linux Node.js 22 e o
   **Startup Command** `npm start` imediatamente antes do primeiro disparo
   manual em `main`. A troca pode reiniciar o site enquanto o pacote antigo ainda
   estiver instalado. Preserve `BACKEND_URL`, `SCM_DO_BUILD_DURING_DEPLOYMENT=true`
   e **HTTPS Only**. O workflow verifica runtime e comando antes de publicar.
3. Aguarde a validação da revisão publicada, do HTML e do proxy. Confira também
   login e logout em um navegador. Se a transição falhar, restaure o pacote
   anterior, o runtime e o comando de inicialização registrados no passo 1.
