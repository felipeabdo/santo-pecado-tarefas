# Santo Pecado Tarefas

App Android pessoal de calendário e tarefas "insistentes", com a identidade do Bloco Santo Pecado.

- Kotlin 1.9 + Jetpack Compose + Glance (widgets)
- Alarme em tela cheia que cobra confirmação, lista de alarmes simultâneos e "me dê X minutos"
- Calendário, categorias, lembretes periódicos do dia, listas de compras e check-up de viagem
- Local com autocomplete, mapa (Google Maps ou Waze) e atalho para Uber ou 99
- Estatísticas por categoria e insights com IA (Gemini, com a sua própria chave)
- Comando por voz ou texto

## Compilar

O GitHub Actions compila a cada push na `main` e gera o artefato `SantoPecadoTarefas-apk` (aba Actions).

Localmente: JDK 17, Android SDK 35 e Gradle 8.9.

    base64 -d app/debug.keystore.b64 > app/debug.keystore
    gradle assembleDebug

O APK sai em `app/build/outputs/apk/debug/app-debug.apk`.

## Chaves

As chaves do Gemini e do Google Maps são digitadas no próprio app (Ajustes) e ficam só no celular. Nenhuma chave está neste repositório.

`app/debug.keystore.b64` é a chave de assinatura de debug padrão do Android (senha `android`); mantém a mesma assinatura entre compilações para o APK novo instalar por cima do antigo.
