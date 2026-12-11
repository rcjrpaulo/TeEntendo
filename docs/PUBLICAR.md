# Como publicar na Google Play (grátis)

Este é o passo a passo para publicar o app na Play Store como **app gratuito**, sem anúncios e sem compras. O app já está preparado tecnicamente:

- Mira o **Android 16 (API 36)**, que é o mínimo exigido pela Play para apps novos desde 31/08/2026.
- O pacote para envio (**.aab**) sai **assinado** com a sua chave de upload.
- Tem **política de privacidade** ([PRIVACIDADE.md](../PRIVACIDADE.md)) e uma tela **ℹ️ Sobre** no modo edição, com os créditos do ARASAAC e o link da política.
- Os materiais da loja estão em [`docs/play-store/`](play-store): ícone 512×512, imagem de destaque 1024×500 e prints.

---

## 0. Antes de tudo: a chave de assinatura

A chave fica **fora do Git**, em `~/te-entendo-chaves/`:

- `upload-keystore.jks`: a chave de upload.
- `keystore.properties`: as senhas (uma cópia também fica na raiz do projeto, ignorada pelo Git).

**Faça backup dessa pasta agora** num lugar seguro, como um gerenciador de senhas ou um pendrive guardado. Se perder a chave, dá para pedir uma nova ao suporte do Google, mas isso dá trabalho e demora. **Nunca** coloque esses arquivos no GitHub.

Para gerar o pacote de envio:

```sh
./gradlew bundleRelease
# Arquivo: app/build/outputs/bundle/release/app-release.aab
```

> ⚠️ **O app instalado no tablet hoje é a versão de teste (debug).** Ela tem uma assinatura diferente da versão da Play Store, então o Android **não deixa instalar a versão da loja por cima**. Para trocar pela versão da loja, é preciso desinstalar a de teste, e **os botões personalizados, fotos e gravações são perdidos**. Anote o que você personalizou antes.

---

## 1. Criar a conta de desenvolvedor

> ✅ **Conta criada em 04/12/2026.**
>
> | | |
> |---|---|
> | Tipo | **Pessoal** (CPF), não organização |
> | Conta Google dona | `rcjrpaulo@gmail.com` |
> | Nome de desenvolvedor (público) | **Paulo R. Cardoso Apps** ("Paulo Cardoso" já era usado por outro desenvolvedor) |
> | ID da conta | `7566081662326480354` |
> | E-mail público do desenvolvedor | `paulocardosodeveloper@gmail.com` |
> | Status de comerciante (DSA/UE) | **Não comerciante**: o endereço e o telefone não aparecem na loja |
> | Taxa de US$ 25 | Paga |
>
> **Verificações:**
> - [x] Aparelho Android (app Google Play Console no celular)
> - [x] Identidade (aprovada)
> - [x] Telefone de contato

**Por que conta pessoal:** a conta de organização exige número D-U-N-S, e o cadastro D&B da empresa ainda tem o endereço antigo. Como o Te Entendo é grátis, a conta pessoal não expõe endereço. Apps pagos no futuro devem ir para uma conta de **organização** da empresa, depois de atualizar o endereço e o D-U-N-S. Se fizer sentido, o Te Entendo pode ser transferido para ela depois.

Como foi feito, para referência:
1. Em https://play.google.com/console, escolher **"Você"** (conta pessoal).
2. Vincular o perfil de pagamentos (nome e endereço iguais aos do documento), informar o e-mail público e responder "Sobre você" e "Apps" (2 a 5 apps; categoria "Apps para crianças ou famílias").
3. Aceitar os termos, pagar **US$ 25** e enviar a foto do documento.
4. Na página inicial do Console: declarar **"Esta não é uma conta de comerciante"**, confirmar o aparelho Android pelo app Google Play Console e, depois da aprovação da identidade, verificar o telefone.

> **Contas pessoais novas** precisam fazer um **teste fechado com pelo menos 12 pessoas, por 14 dias seguidos**, antes de poder publicar para todo mundo (passo 5).

---

## 2. Criar o app no Console

> ✅ **App criado em 04/12/2026** (ID `4974270259907758058`).
>
> | Etapa | Status |
> |---|---|
> | Política de privacidade, anúncios (não), login (não), ID de publicidade (não), app governamental (não), recursos financeiros (nenhum), saúde (nenhum) | ✅ |
> | Categoria **Educação** + e-mail e site de contato | ✅ |
> | Página da loja: textos, ícone, destaque, 4 prints de celular e 6 de tablet (7" e 10") | ✅ |
> | Teste fechado "Alpha": país **Brasil** + versão 10 (1.9) enviada como **rascunho** | ✅ |
> | Classificação de conteúdo (IARC): **Livre** | ✅ |
> | Público-alvo: todas as idades (fora do programa "Aprovado por Professores" por enquanto) | ✅ |
> | Segurança dos dados (loja mostra "Nenhuma coleta de dados") | ✅ |
> | Testadores via Grupo do Google `testadores-te-entendo@googlegroups.com` (qualquer pessoa entra sozinha; membros visíveis só ao dono; boas-vindas com os links). Troca da lista de e-mails para o grupo aprovada em 04/12/2026. Links: grupo https://groups.google.com/g/testadores-te-entendo · opt-in https://play.google.com/apps/testing/br.teentendo.app · loja https://play.google.com/store/apps/details?id=br.teentendo.app | 🟡 |
> | Enviado para revisão em 04/12/2026 (14 mudanças; o Google diz até 7 dias) | ✅ |
> | Versão 12 (2.1) enviada ao teste fechado Alpha em 10/12/2026 (tutorial + contato de sugestões), lançamento completo, em revisão | 🟡 |

1. Clique em **Criar app** e preencha:
   - **Nome do app:** `Te Entendo: CAA para Autismo` (28 caracteres).
   - O identificador do app é `br.teentendo.app`. Ele é **permanente**: depois do primeiro envio não pode mudar.
   - **Idioma padrão:** Português (Brasil).
   - **App ou jogo:** App.
   - **Gratuito ou pago:** **Gratuito**. ⚠️ Depois de publicado como gratuito, o app não pode virar pago.
2. Aceite as declarações e crie.

---

## 3. Configurar o app ("Configure seu app")

O Console mostra uma lista de tarefas. Estas são as respostas para cada uma.

### Política de privacidade
Use o link: `https://github.com/rcjrpaulo/TeEntendo/blob/main/PRIVACIDADE.md`
> Esse link só funciona com o **repositório público**. Se preferir manter o repositório privado, publique o texto do `PRIVACIDADE.md` em outro endereço público (por exemplo, um Google Sites) e use esse link no Console e no app (constante `PRIVACY_URL` em `MainActivity.kt`).

### Acesso ao app
Marque **"Todas as funcionalidades estão disponíveis sem restrições de acesso"** e adicione a instrução para o revisor:
> Para editar botões e ver a tela Sobre: segure o cadeado 🔒 no canto superior direito por 2 segundos.

### Anúncios
**Não, meu app não contém anúncios.**

### Classificação do conteúdo (questionário IARC)
- **Categoria:** Referência, notícias ou educação (ou "Todos os outros tipos de app").
- Responda **Não** para violência, sexo, linguagem imprópria, drogas, jogos de azar, terror e conteúdo gerado por usuários compartilhado com outros.
- **Usuários interagem ou trocam conteúdo?** Não.
- **Compartilha a localização?** Não.
- **Permite compras digitais?** Não.
- **Acesso irrestrito à internet?** Não. O app só baixa símbolos do ARASAAC.
- A classificação esperada é **Livre (L)**.

### Público-alvo e conteúdo
- **Faixas etárias:** marque as faixas de crianças (5 anos ou menos, 6 a 8, 9 a 12) e também **18+**, já que pais e terapeutas configuram o app.
- Como inclui crianças, o app entra na **Política para Famílias**. Ele já cumpre os requisitos: não tem anúncios, não coleta dados, não pede localização, não usa ID de publicidade e tem política de privacidade.
- **"O app pode atrair crianças sem querer?"**: ao marcar faixas infantis, essa pergunta não se aplica.

### Segurança dos dados
O app **não envia nada para o desenvolvedor**. A única coisa que sai do aparelho é a **palavra digitada na busca de símbolos**, que vai para o ARASAAC. A resposta mais segura é declarar isso:

- **O app coleta ou compartilha algum dos tipos de dados obrigatórios?** Sim.
- **Os dados são criptografados em trânsito?** Sim (HTTPS).
- **Os usuários podem pedir a exclusão dos dados?** O app não guarda nada em servidor. Escolha a opção que diz que os dados não são retidos, ou explique que basta apagar o app.
- **Tipo de dado:** Atividade no app → **Histórico de pesquisa no app**.
  - Coletado: **Sim**. Compartilhado: **Não**, porque é um envio feito por ação do usuário para buscar o conteúdo pedido, o que a Play não considera compartilhamento.
  - Processado de forma efêmera: **Sim**. Coleta **opcional**. Finalidade: **Funcionalidade do app**.
- Todos os outros tipos (localização, contatos, fotos, **áudio**, identificadores etc.): **não coletados**. As fotos e gravações **ficam no aparelho**, e a Play só considera "coleta" o que sai do aparelho.

### Outras declarações
- **App de notícias:** Não.
- **App governamental:** Não.
- **Recursos financeiros:** nenhum.
- **Apps de saúde:** o app é uma ferramenta de comunicação, não um dispositivo médico. Se o formulário perguntar, escolha a opção de app sem recursos de saúde (ou "acessibilidade/comunicação", se houver). **Não** diga na descrição que o app "trata" ou "melhora" o autismo.

### Categoria e contato
- **Categoria:** **Educação**. Outra opção é "Comunicação".
- **Tags:** educação, acessibilidade, crianças.
- **E-mail de contato:** o mesmo do passo 1.

---

## 4. Página da loja ("Página principal da loja")

Os textos prontos estão em [`docs/play-store/textos-da-loja.md`](play-store/textos-da-loja.md). As imagens:

| Campo | Arquivo |
|---|---|
| Ícone (512×512) | `docs/play-store/icone-512.png` |
| Recurso gráfico (1024×500) | `docs/play-store/destaque-1024x500.png` |
| Capturas de **tablet de 7"** e **de 10"** | `docs/play-store/screenshots-tablet-16x9/*.png` (1920×1080; a Play só aceita 16:9 ou 9:16, então são os prints de `screenshots/` com faixas laterais) |
| Capturas de tela do **telefone** (mínimo 2) | `docs/play-store/screenshots-celular/*.png` (1080×1920) |

> Desde a versão 1.9 o app funciona em **tablets e celulares**: no tablet fica na horizontal e no celular, em pé, com a grade reorganizada. Em **Alcance e dispositivos → Catálogo de dispositivos**, confira se celulares e tablets aparecem como compatíveis.

---

## 5. Teste fechado (obrigatório para conta pessoal nova)

1. Vá em **Testar e lançar → Teste → Teste fechado** e crie uma faixa (por exemplo, "Testadores").
2. Em **Testadores**, crie uma lista de e-mails com **pelo menos 12 pessoas**: família, amigos, outros pais e terapeutas. Todas precisam ter conta Google e Android.
3. Em **Criar versão**, envie o `app-release.aab`.
   - A **Assinatura de apps do Google Play** é ativada automaticamente: o Google guarda a chave final e você só usa a chave de upload.
   - Escreva as notas da versão (sugestão no arquivo de textos).
4. Envie para revisão. Depois de aprovado, mande o **link de participação** para os testadores. Cada um precisa **aceitar o convite e instalar o app pelo link**.
5. Os 12 precisam **continuar inscritos por 14 dias seguidos**. Peça que abram o app algumas vezes.
6. Depois dos 14 dias, vá no **Painel** e peça **acesso à produção**. O formulário pergunta como foi o teste. Responda com sinceridade (quantas pessoas, o que melhorou etc.).

---

## 6. Publicar para todos (produção)

1. Em **Produção → Criar versão**, envie o mesmo `.aab` ou um mais novo, com `versionCode` maior.
2. **Países:** comece pelo Brasil e acrescente outros depois, se quiser.
3. Envie para revisão. A primeira revisão pode levar de alguns dias a uma semana.

---

## 7. Atualizações futuras

1. Aumente `versionCode` (sempre +1) e `versionName` em `app/build.gradle.kts`.
2. Rode `./gradlew bundleRelease` e envie o novo `.aab` no Console.
3. **Uma vez por ano** a Play exige mirar a versão mais nova do Android (`targetSdk`). O Console avisa com antecedência.

---

## Licenças: resumo do que mantém o app regular

- **Símbolos ARASAAC (CC BY-NC-SA 4.0):**
  - **sem fins comerciais**: o app é gratuito, sem anúncios e sem compras;
  - **com crédito**: tela Sobre, editor, README e descrição da loja;
  - **mesma licença**: os símbolos continuam com a licença deles.
- O ARASAAC pede que os materiais criados com os símbolos sejam compartilhados com a mesma licença. Deixar o repositório público é a forma mais simples de estar em dia com isso.
- O código não usa bibliotecas de terceiros.
