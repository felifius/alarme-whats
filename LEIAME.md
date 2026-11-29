# Alarme Whats

Toca um alarme alto (mesmo no silencioso) quando chega mensagem no WhatsApp de contatos escolhidos.
É só para Android e para uso próprio. Não tem internet, servidor nem anúncio: tudo fica no celular.

## Como instalar (Android Studio)

1. Instale o Android Studio: https://developer.android.com/studio
2. Descompacte o zip e abra a pasta `AlarmeWhats` em **File > Open**. Espere o Gradle sincronizar (na primeira vez, ele baixa algumas coisas).
3. No celular, ative a depuração USB: em **Configurações > Sobre o telefone**, toque 7 vezes em "Número da versão". Depois, em **Opções do desenvolvedor**, ligue a **Depuração USB**.
4. Ligue o celular no computador pelo cabo, escolha o aparelho no topo do Android Studio e clique em ▶ **Run**.

Instalando assim (pelo cabo), o Android não bloqueia a permissão de acesso às notificações.

### Se preferir gerar um APK

Use **Build > Build App Bundle(s) / APK(s) > Build APK(s)**. O arquivo fica em `app/build/outputs/apk/debug/app-debug.apk`.
Se você instalar o APK pelo gerenciador de arquivos, o Android 13 ou mais novo mostra "Configuração restrita" ao liberar o acesso às notificações. Para resolver, vá em **Configurações > Apps > Alarme Whats**, toque em **⋮** e depois em **Permitir configurações restritas**.

## Primeiro uso

1. Abra o app e toque em **Liberar** em cada item com ❌ (acesso às notificações, bateria e tela cheia).
2. Peça para alguém mandar uma mensagem. O nome aparece em "Mensagens recentes". Toque em **+** para cadastrar com o nome exato.
3. Você também pode digitar um nome ou número em "Contatos".
4. Use **Testar alarme agora** para ouvir o som.

## Como funciona

- O app lê só as notificações do WhatsApp e do WhatsApp Business.
- O remetente é comparado pelo nome que aparece na notificação (ignorando acentos e maiúsculas) ou pelo número, para quem não está salvo na agenda.
- O alarme usa o toque de alarme padrão do celular, sobe o volume de alarme para o máximo e vibra. Ele para pelo botão **Parar** ou sozinho depois de 3 minutos, e então o volume volta ao que era.
- Depois de tocar, o mesmo contato fica 60 segundos sem disparar de novo, para não tocar a cada mensagem de uma rajada.

## Limitações

- Se a conversa estiver silenciada ou as notificações do WhatsApp estiverem desligadas, não chega notificação, e o app não fica sabendo de nada.
- Se o "Não perturbe" estiver em "Silêncio total", nem alarmes tocam.
- Em alguns aparelhos (Xiaomi, Samsung, Motorola), também é preciso liberar o "Início automático" ou deixar a bateria do app como "Sem restrições".
- Depois de atualizar o app, às vezes é preciso desligar e religar o acesso às notificações.

## Arquivos principais

- `WaListener.kt`: recebe as notificações e decide se dispara.
- `Matcher.kt`: compara nomes e números.
- `AlarmPlayer.kt`: toca o som, vibra e mostra a notificação de alarme.
- `AlarmActivity.kt`: tela cheia com o botão Parar.
- `MainActivity.kt`: tela de configuração.
- `Prefs.kt`: configurações salvas no celular.
