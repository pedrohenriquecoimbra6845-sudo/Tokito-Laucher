# TokiAuth Original: compra pelo site (Base44)

O jogo **não pede mais para colar chave**. A compra termina no site (`https://tokitolauncher.base44.app`),
que **assina a licença e traz o jogador de volta pro jogo**. A conta vira **Original** sozinha.

```
Plag Launcher ── botão "Comprar" ──▶ site (Base44) ── pagamento ──▶ backend assina a licença
      ▲                                                                   │
      └──────────── plag://tokiauth/activate?license=TKA1... ◀────────────┘
```

## 0. O que falta para funcionar (3 passos)

1. **Chave da loja** (arquivo `TOKIAUTH_SHOP_KEY.pem`, enviado no chat): no Base44, abra o app da loja →
   **Settings / Secrets** (segredos do backend) → crie o segredo **`TOKIAUTH_SHOP_KEY`** e cole o conteúdo inteiro do
   arquivo (da linha `-----BEGIN PRIVATE KEY-----` até `-----END PRIVATE KEY-----`).
   Ela fica **só no Base44**, nunca no GitHub e nunca no navegador.
2. **Prompt**: cole o texto da seção 4 no chat do Base44 e deixe ele montar as páginas e a função.
3. **Teste sem pagar** (seção 5) e depois um pagamento real de R$ 3.

## 1. O que o jogo manda para o site

O botão **Comprar** abre:

```
https://tokitolauncher.base44.app/?player=<nome>&return=<link de volta>&price=3
```

| Parâmetro | O que é |
|-----------|---------|
| `player`  | nome do jogador (a licença vale só para esse nome, sem diferenciar maiúsculas) |
| `return`  | link para voltar pro jogo: `plag://tokiauth/activate` (Plag Launcher), `tokito://tokiauth/activate` (Tokito Launcher) ou `tokitopreview://tokiauth/activate` (Tokito Preview). **Use exatamente o que veio**, só acrescente `?license=...` |
| `price`   | valor em reais (hoje 3) |

## 2. O que o site precisa fazer

1. Ler `player` e `return` da URL e guardar no pedido. **Só aceitar `return` que comece com um dos três links acima**
   (assim o site não serve para redirecionar o jogador para outro lugar).
2. Cobrar o jogador (Pix, Stripe etc.).
3. **Só depois que o servidor confirmar o pagamento** (webhook ou consulta ao provedor), chamar a função de backend `signLicense(player)` (abaixo).
4. Redirecionar para `return + "?license=" + encodeURIComponent(license)`.
   Também mostre um botão grande **"Voltar para o Plag Launcher"** com esse mesmo link (o Chrome às vezes bloqueia redirecionamento automático para um app sem toque do usuário) e a chave em texto para copiar (o jogo também aceita colar a chave em "Já tenho uma chave").

Nunca assine a licença no navegador nem na página de "sucesso" sem confirmar o pagamento no servidor.

## 3. Função que assina a licença (backend, Deno / Node 20+)

A chave privada é o segredo **`TOKIAUTH_SHOP_KEY`** (conteúdo do arquivo `.pem`, que começa com
`-----BEGIN PRIVATE KEY-----`). Esta função foi testada com a chave real: a licença que ela gera passa na mesma
verificação do app (ECDSA P-256 / SHA-256, assinatura crua de 64 bytes).

```js
const b64url = (bytes) =>
  btoa(String.fromCharCode(...new Uint8Array(bytes))).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");

// kind: "std" (TokiAuth Original, R$ 3) ou "colors" (Cores Plag, R$ 1). Qualquer outro valor é recusado.
export async function signLicense(player, kind = "std") {
  if (kind !== "std" && kind !== "colors") throw new Error("produto inválido");
  const pem = Deno.env.get("TOKIAUTH_SHOP_KEY"); // no Node: process.env.TOKIAUTH_SHOP_KEY
  const der = Uint8Array.from(
    atob(pem.replace(/-----[A-Z ]+-----/g, "").replace(/\s+/g, "")),
    (c) => c.charCodeAt(0),
  );
  const key = await crypto.subtle.importKey("pkcs8", der, { name: "ECDSA", namedCurve: "P-256" }, false, ["sign"]);
  const payload = new TextEncoder().encode(
    JSON.stringify({ n: player.trim().toLowerCase(), k: kind, i: Math.floor(Date.now() / 1000) }),
  );
  const signature = await crypto.subtle.sign({ name: "ECDSA", hash: "SHA-256" }, key, payload);
  return `TKA1.${b64url(payload)}.${b64url(signature)}`;
}
```

Formato da licença: `TKA1.<payload em base64url>.<assinatura em base64url>`. A chave do site **só** pode emitir licença
comum (`"k": "std"`) e a das Cores Plag (`"k": "colors"`); a licença `admin` só existe com a chave do admin
(workflow `tokiauth-license.yml`). Uma licença `colors` **não** vira conta Original (o app confere o tipo).

## 4. Prompt pronto para colar no Base44

> Crie o fluxo de compra do "TokiAuth Original" do Plag Launcher (launcher de Minecraft para Android).
>
> **Página inicial**: recebe `?player=<nome>&return=<link>&price=3`. Só aceite um `return` que comece com `plag://tokiauth/activate`, `tokito://tokiauth/activate` ou `tokitopreview://tokiauth/activate`; se for outro, mostre um erro e não deixe comprar. Mostre o nome do jogador (somente leitura), o preço R$ 3,00 (pagamento único) e o botão "Comprar". Ao clicar, crie um Pedido (entidade Order com player, returnUrl, status = "pendente", license vazio) e inicie o pagamento (Stripe, com Pix se estiver disponível).
>
> **Confirmação**: só marque o Pedido como "pago" no BACKEND, depois que o servidor confirmar o pagamento (webhook ou consulta ao provedor). Nunca confie na página de sucesso do navegador.
>
> **Função de backend `getLicense(orderId)`**: se o Pedido estiver "pago" e ainda sem licença, gere a licença com o código `signLicense(player)` abaixo (usa o segredo `TOKIAUTH_SHOP_KEY`, que eu já cadastrei), guarde no Pedido e devolva; se já tiver licença, devolva a mesma; se não estiver pago, responda 403.
>
> **Página de sucesso**: chame `getLicense`, mostre um botão grande "Voltar para o Plag Launcher" com o link `returnUrl + "?license=" + encodeURIComponent(licença)`, tente abrir esse link automaticamente e mostre também a chave em texto com um botão de copiar. Se o pagamento falhar, não gere nada.
>
> Nunca assine a licença no navegador e nunca mostre o segredo.
>
> Código de `signLicense` (use exatamente este):
> ```js
> (cole aqui o código da seção 3)
> ```

## 5. Testar sem pagar

1. No Plag Launcher: **Conta → TokiAuth → Já tenho uma chave**, cole a licença de teste (enviada no chat) com a conta
   chamada **TesteToki**. A conta deve virar **Original**.
2. Para testar o caminho de volta do site: abra no celular `plag://tokiauth/activate?license=<licença>`; o Plag deve abrir
   e ativar a conta daquele nome.
3. Depois de montar o site, faça uma compra real de R$ 3 com um nome de teste e confira que o botão
   "Voltar para o Plag Launcher" abre o app.

## 6. Segundo produto: Cores Plag (R$ 1)

As **Cores Plag** (arco-íris, gradiente e grafite, valem em todos os temas) usam **a mesma loja e a mesma chave**,
só muda o produto. O botão **Comprar por R$ 1,00** (Temas / Configs → Cores Plag) abre:

```
https://tokitolauncher.base44.app/?player=<nome>&return=<link de volta>&price=1&product=colors
```

O que o site precisa fazer de diferente:

1. Ler também `product` (aceitar só `colors`; sem `product` é o TokiAuth Original, `std`).
2. **O preço vem do servidor, não da URL:** `std` = R$ 3,00, `colors` = R$ 1,00. Ignore o `price` da URL na hora de cobrar
   (quem editar o link não pode pagar menos).
3. Depois do pagamento confirmado, chamar `signLicense(player, "colors")` e voltar com
   `return + "?license=" + encodeURIComponent(license)`. O app reconhece o tipo sozinho, abre a tela das cores e avisa
   "Cores Plag liberadas".
4. Guardar `product` no Pedido, para que `getLicense(orderId)` assine o tipo certo (`std` ou `colors`).

Acrescente ao prompt da seção 4:

> **Segundo produto "Cores Plag"**: a página inicial também aceita `&product=colors`. Nesse caso mostre "Cores Plag (arco-íris, gradiente e grafite)" por R$ 1,00 (pagamento único), guarde `product = "colors"` no Pedido e, em `getLicense`, use `signLicense(player, "colors")`. Sem `product`, continua o TokiAuth Original (`signLicense(player, "std")`, R$ 3,00). O valor cobrado é sempre o do servidor (R$ 3,00 ou R$ 1,00), nunca o `price` da URL. Rejeite qualquer outro valor de `product`.

Teste sem pagar: abra no celular `plag://tokiauth/activate?license=<licença colors>`; o app deve avisar "Cores Plag liberadas"
(e **não** deve transformar nenhuma conta em Original). A licença de admin libera as cores de graça.

## 7. Limites honestos

- TokiAuth Original **não é** uma conta Mojang / Microsoft: servidores que checam o login premium não a aceitam.
- A conferência é feita no aparelho (sem servidor). Quem editar o app consegue burlar; isso protege contra
  compartilhamento casual, não contra quem modifica o launcher.
- As **Cores Plag** valem pela mesma conferência no aparelho: quem editar o app consegue liberar as cores sem pagar.
  O app é de código aberto (GPL), então isso é esperado e a conferência existe para o uso normal.
- Se a chave privada do site vazar, gere outra, troque a chave pública em `TokiAuthLicense.kt` e lance uma versão nova.
