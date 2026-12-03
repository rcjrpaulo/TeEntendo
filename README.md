# Minha Voz

App Android de comunicação (prancha de CAA) para tablet — feito para o Xiaomi Redmi Pad SE.

Botões grandes com imagem + texto; ao tocar, o tablet fala a frase (voz do Android em pt-BR ou uma gravação própria).

## Funcionalidades
- Duas abas: **Botões** (mensagens prontas) e **Frases** (palavras básicas para montar frases: toque nas palavras, ▶ Falar diz a frase toda, ⌫ apaga a última, 🗑 limpa)
- Botões padrão: Sim, Não, Banheiro, Dor, Dormir, Sair, Entrar
- Modo edição (segurar o 🔒 por 2 s): adicionar, editar, excluir e reordenar botões
- Por botão: texto, frase falada, emoji ou foto da galeria, cor, voz gravada
- "Sem notificações": liga o Não perturbe só enquanto o app está aberto
- "Travar app": fixa o app na tela (Início/Voltar/recentes bloqueados); destravar só pelo modo edição
- Tela cheia, paisagem fixa, tela sempre ligada, "voltar" desativado fora da edição

## Build
Requer JDK 17 e Android SDK (compileSdk 36).

```sh
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

## Código
- `app/src/main/java/br/minhavoz/app/MainActivity.kt` — UI, fala, editor, modo sem notificações
- `app/src/main/java/br/minhavoz/app/CardStore.kt` — modelo e persistência dos botões (JSON em SharedPreferences; fotos e áudios em `files/`)
