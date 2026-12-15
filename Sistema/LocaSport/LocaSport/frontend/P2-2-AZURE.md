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
az webapp deploy --resource-group '<grupo-do-frontend>' --name '<app-service-do-frontend>' --src-path $pacote --type zip
```

Após publicar, confira login, atualização da página, upload e logout pelo endereço do frontend. Confirme o comportamento do limite de login em múltiplas conexões, pois o endereço remoto que chega ao backend pode ser compartilhado pelo proxy.
