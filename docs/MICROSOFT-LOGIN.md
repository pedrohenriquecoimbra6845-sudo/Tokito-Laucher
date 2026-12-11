# Login da Microsoft no Plag Launcher

O Plag é um fork do Zalith Launcher 2 e **não tem um app da Microsoft próprio ainda**. Sem esse app, o botão
"Entrar com a Microsoft" não consegue funcionar. Isso não é bug do código: é uma regra da Microsoft e da Mojang.
Contas **offline** e **TokiAuth** continuam funcionando normalmente.

## Por que não entra

1. Para entrar com uma conta Microsoft, todo launcher precisa de um **app registrado na Microsoft** (o "Application
   (client) ID").
2. Desde 2023, a Mojang só deixa o app falar com os serviços do Minecraft se ele foi **aprovado por ela**. App novo e
   não aprovado recebe o erro `403 Invalid app registration` na última etapa do login.
3. O Plag **não usa o ID de outro launcher** nem o do launcher oficial. Isso seria fingir ser outro programa, e a Mojang
   e os donos desses launchers não permitem. Por isso o launcher sem ID simplesmente avisa e não tenta.

## Passo a passo (uma vez só)

Dá para fazer tudo pelo celular, no navegador.

1. Entre em https://portal.azure.com com a sua conta Microsoft e abra **Microsoft Entra ID**, depois
   **App registrations**, depois **New registration**.
   - Nome: `Plag Launcher` (ou outro; é o nome que aparece na tela de login).
   - Supported account types: **Personal Microsoft accounts only** (ou "multitenant and personal accounts").
   - Redirect URI: pode deixar vazio.
2. Depois de criar, abra **Authentication** e ligue **Allow public client flows** (Sim). Salve.
3. Na página **Overview** copie o **Application (client) ID** (um código parecido com
   `00000000-0000-0000-0000-000000000000`).
4. Peça a aprovação da Mojang no formulário oficial: https://aka.ms/mce-reviewappid. Eles pedem o ID, o nome do app e
   para que ele serve. **A resposta é deles e pode demorar dias ou semanas** (e pode ser negada).
5. No Plag, abra **Configurações, Launcher, Login da Microsoft: ID do app** e cole o ID. Não precisa compilar de novo.

Se preferir deixar o ID já dentro do APK, crie o secret `OAUTH_CLIENT_ID` no GitHub (Settings, Secrets and variables,
Actions) com o mesmo código e rode o build. Secret vazio é ignorado.

## O que cada erro quer dizer

| Erro no launcher | Causa | O que fazer |
| --- | --- | --- |
| "precisa do ID de um app registrado" | Não tem ID (ou o que foi colado não é um ID) | Passo 5 acima |
| "A Microsoft não aceitou o ID do app: ..." | O ID não existe, ou o app não aceita contas pessoais / fluxo público | Passos 1 e 2 |
| "os serviços do Minecraft recusaram este app (403)" | O app ainda não foi aprovado pela Mojang | Passo 4 e esperar |

## Segurança

O Application (client) ID **não é segredo** (ele aparece na tela de login). Mesmo assim, nunca cole tokens, senhas ou
"client secrets" em issues, logs ou no repositório. O Plag usa o fluxo por código de dispositivo, que não precisa de
secret nenhum.
