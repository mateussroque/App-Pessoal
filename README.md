# Prumo

App para organizar a rotina de ponta a ponta com uma mão: estudos, treinos, trabalho, refeições e água. Existe para iPhone, Android e Windows.

## Recursos

- **Hoje:** linha do tempo com blocos da rotina, compromissos do Calendário e tarefas do dia
- **Sua rotina, do seu jeito:** uma conversa inicial monta o dia, e você cria as atividades que quiser
- **Foco:** timer com pausa, descanso entre séries e lista de exercícios ou passos
- **Silêncio:** ao iniciar o timer, liga o Foco do iPhone ou o Não Perturbe do Android e do Windows, nas atividades que você escolher
- **Sempre à vista:** contagem ao vivo e botões na Ilha Dinâmica do iPhone ou na notificação fixa do Android, sem abrir o app
- **Notificações:** marcar, adiar ou iniciar direto no aviso; o que já foi feito não toca
- **Água:** um toque por copo, com lembrete contado a partir do último
- **Widgets** no iPhone e no Android; **Siri e Atalhos** no iPhone
- **Privacidade:** sem login e sem servidor; os dados ficam só no aparelho, com backup em arquivo

## Documentação

- [Mapa do app: fluxo, regras e integrações](docs/PLANO.md)
- [Como instalar no iPhone pelo Windows](docs/INSTALAR.md) e a [alternativa com o xtool](docs/INSTALAR-XTOOL.md)
- [Como instalar no Android e no Windows](docs/INSTALAR-ANDROID-WINDOWS.md)

## Tecnologia

**iPhone:** Swift, SwiftUI, ActivityKit, WidgetKit, App Intents e EventKit. Requer iOS 17 ou superior.

**Android e Windows:** Kotlin e Compose Multiplatform. Requer Android 8 ou superior, ou Windows 10 ou superior.

| Pasta | Conteúdo |
|---|---|
| `Core/` | Regras do app, com testes |
| `App/` | Telas, notificações, calendário e Siri |
| `Shared/` | Código comum ao app e aos widgets |
| `Widget/` | Ilha Dinâmica, tela bloqueada e widgets |
| `UITests/` | Testes de interface no simulador |
| `kotlin/core/` | As mesmas regras em Kotlin, com os mesmos testes |
| `kotlin/ui/` | Telas comuns ao Android e ao Windows |
| `kotlin/android/` | Notificações, despertador, widgets e calendário |
| `kotlin/desktop/` | Janela, ícone ao lado do relógio e avisos no Windows |

## Desenvolvimento

### iPhone

Testar as regras, em qualquer sistema com Swift:

```bash
swift test --package-path Core
```

Abrir no Xcode, em um Mac:

```bash
brew install xcodegen && xcodegen generate && open Rotina.xcodeproj
```

Sem Mac, cada envio para a `main` testa e compila o app no GitHub Actions. Se tudo passar, o instalador sai em [Releases](https://github.com/mateussroque/App-Pessoal/releases/tag/instalador).

### Android e Windows

Requer JDK 21 e o SDK do Android. Dentro de `kotlin/`:

```bash
./gradlew :core:test :desktop:test :android:testDebugUnitTest
```

```bash
./gradlew :desktop:run
```

O GitHub Actions também testa e monta os dois instaladores, em [Releases](https://github.com/mateussroque/App-Pessoal/releases/tag/android-windows).
