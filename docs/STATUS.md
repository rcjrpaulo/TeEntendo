# Status do projeto: o que foi feito e o que falta

**Última atualização:** 10 de dezembro de 2026, versão **2.1**

O **Te Entendo** (antes chamado "Minha Voz") é um app Android gratuito de comunicação alternativa (CAA) feito para tablets e que também funciona em celulares. Foi criado para ajudar uma criança autista a se comunicar e testado num Xiaomi Redmi Pad SE.

---

## ✅ O que já foi feito

### Histórico de versões

| Versão | O que mudou |
|---|---|
| **1.0** | App inicial: botões grandes com imagem e texto que falam ao tocar (Sim, Não, Banheiro, Dor, Dormir, Sair, Entrar). Botões editáveis: texto, frase falada, emoji ou foto, cor, voz gravada. |
| **1.1** | "Sem notificações": liga o Não perturbe enquanto o app está aberto. |
| **1.2** | Tela sempre na horizontal. |
| **1.3** | "Travar app": fixação de tela do Android, para a criança não sair do app. Testado no tablet real. |
| **1.4** | Abas: **Botões** (mensagens prontas) e **Frases** (montar frases com palavras: ▶ Falar, ⌫, 🗑). |
| **1.5** | **Pastas** (Comidas, Sentimentos, Lugares, Pessoas, Brinquedos), **posições fixas** (excluir deixa a casa vazia) e **símbolos ARASAAC**, que já vêm no app e podem ser buscados no editor. |
| **1.6** | Pronto para a Play Store: novo nome **Te Entendo** (`br.teentendo.app`), Android 16 (targetSdk 36), só para tablets, tela **ℹ️ Sobre**, ícone adaptativo, assinatura de release. |
| **1.7** | Links atualizados para o repositório renomeado (`rcjrpaulo/TeEntendo`). |
| **1.8** | Nome antigo removido de todo lugar: pacote do código `br.teentendo.app`, pasta do projeto `~/te-entendo` e pasta das chaves `~/te-entendo-chaves`. |
| **1.9** | **Também funciona em celular**: em pé, grade 2×4 (Botões) e 3×7 (Frases), mesmas casas e ordem do tablet; controles menores, faixa extra no modo edição, editor e busca de símbolos adaptados. O tablet continua igual. |
| **2.0** | **Tutorial de primeiro uso**: passo a passo para o adulto em 17 passos, com a parte explicada acesa na tela real do app (botões, abas, frases, pastas, modo edição, editor, travar app, sem notificações, Sobre). Abre sozinho numa instalação nova; pode ser pulado e revisto em ℹ️ Sobre → ❓ Ver tutorial. |
| **2.1** | **Sugestões e problemas**: contato `paulocardosodeveloper@gmail.com` no ℹ️ Sobre, botão ✉️ Sugestões (abre o e-mail com assunto e versão do app/Android preenchidos), passo novo no tutorial (agora 18 passos), seção no README e política de privacidade atualizada. Enviada ao teste fechado (Alpha) da Play em 10/12/2026. |

### Publicação na Play Store: preparação técnica
- [x] targetSdk 36, a exigência da Play para apps novos desde 31/08/2026.
- [x] Voltar bloqueado fora do modo edição (via `OnBackInvokedCallback`, obrigatório no Android 16).
- [x] Orientação horizontal mantida em tablets com Android 16 ou mais novo (`PROPERTY_COMPAT_ALLOW_RESTRICTED_RESIZABILITY`).
- [x] Tablets e celulares (`supports-screens` sem mínimo de tela); layout compacto quando a menor largura da tela é menor que 600dp. Capturas de celular em `docs/play-store/screenshots-celular/`.
- [x] Tela **Sobre** com versão, privacidade, créditos ARASAAC e link do código.
- [x] Ícone adaptativo; ícone da loja 512×512 e recurso gráfico 1024×500.
- [x] Chave de upload criada:
  - fica fora do Git, em `~/te-entendo-chaves/`;
  - tem backup no Google Drive pessoal, em `apps/te-entendo-chaves/`.
- [x] Pacote `.aab` assinado gerado e versão de release testada no emulador.
- [x] [Política de privacidade](../PRIVACIDADE.md) publicada no repositório público.
- [x] Passo a passo de publicação com as respostas dos formulários: [PUBLICAR.md](PUBLICAR.md).
- [x] Textos da loja, ícone, imagem de destaque e prints: [`play-store/`](play-store).
- [x] Licença do código: **GPL-3.0**. Os símbolos ARASAAC seguem CC BY-NC-SA 4.0.
- [x] Repositório público no GitHub.

### Nome do app
- "Comunicação Alternativa" foi descartado: é genérico, não pode ser registrado no INPI, e já existe "Comunicação Alternativa - CAA" na Play.
- "Minha Voz" foi descartado: há um app de CAA com esse nome na App Store e a marca está registrada no INPI na classe 9 (software).
- **Te Entendo** foi escolhido. Em 04/12/2026 não havia conflito na Play nem no INPI (busca por radical), e o domínio `teentendo.com.br` estava livre.

### Documentação
- [x] [README](../README.md) com guia de uso de cada funcionalidade e prints.

---

## ⏳ O que falta fazer

### Para publicar (precisa ser feito por você)
- [ ] **Registrar o domínio `teentendo.com.br`** (registro.br), antes que alguém registre.
- [x] **Conta de desenvolvedor criada** em 04/12/2026: pessoal, `rcjrpaulo@gmail.com`, "Paulo R. Cardoso Apps", não comerciante, US$ 25 pagos, aparelho Android confirmado ([PUBLICAR.md, passo 1](PUBLICAR.md#1-criar-a-conta-de-desenvolvedor)).
- [ ] **Aprovação da identidade** pela Google (documentos enviados em 04/12) e depois **verificação do telefone**. Só então o botão "Criar app" libera.
- [ ] **Criar o app e preencher os formulários** com as respostas prontas ([passos 2 a 4](PUBLICAR.md#2-criar-o-app-no-console)).
- [ ] **Teste fechado: 12 testadores por 14 dias seguidos** (obrigatório para conta pessoal nova). Juntar e-mails de familiares, amigos, pais e terapeutas.
- [ ] Pedir **acesso à produção** e publicar.
- [ ] (Opcional) **Registrar a marca "Te Entendo" no INPI**, classe 9, e talvez 41 e 44. Antes, repetir a busca exata.

### Melhorias sugeridas (ainda não pedidas)
- [ ] **Backup e restauração dos botões**, exportando um arquivo. Isso permite passar as personalizações do "Minha Voz" antigo para o Te Entendo e trocar de tablet sem perder nada.
- [ ] **Escolher a voz, a velocidade e o tom dentro do app.** Hoje a voz é a do Android e a velocidade é fixa.

---

## Onde está cada coisa

| O quê | Onde |
|---|---|
| Código | `app/src/main/java/br/teentendo/app/` (pacote `br.teentendo.app`, que é também o identificador do app na Play) |
| Símbolos padrão | `app/src/main/assets/arasaac/` |
| Chave de assinatura | `~/te-entendo-chaves/` (Mac) e Google Drive pessoal em `apps/te-entendo-chaves/` |
| APK de teste | Google Drive pessoal, arquivo `TeEntendo-x.y.apk` |
| Pacote da Play | `./gradlew bundleRelease` gera `app/build/outputs/bundle/release/app-release.aab` |
