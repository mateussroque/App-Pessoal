# Prumo

App de iPhone para organizar a rotina de ponta a ponta com uma mão: estudos, treinos, trabalho, refeições e água.

## Recursos

- **Hoje:** linha do tempo com blocos da rotina, compromissos do Calendário e tarefas do dia
- **Foco:** timer com pausa, descanso entre séries e lista de exercícios ou passos
- **Ilha Dinâmica e tela bloqueada:** contagem ao vivo e botões, sem abrir o app
- **Notificações:** marcar, adiar ou iniciar direto no aviso; o que já foi feito não toca
- **Água:** um toque por copo, com lembrete contado a partir do último
- **Widgets, Siri e Atalhos**
- **Privacidade:** sem login e sem servidor; os dados ficam só no iPhone, com backup em arquivo

## Documentação

- [Mapa do app: fluxo, regras e integrações](docs/PLANO.md)
- [Como instalar no iPhone pelo Windows](docs/INSTALAR.md) e a [alternativa com o xtool](docs/INSTALAR-XTOOL.md)

## Tecnologia

Swift, SwiftUI, ActivityKit, WidgetKit, App Intents e EventKit. Requer iOS 17 ou superior.

| Pasta | Conteúdo |
|---|---|
| `Core/` | Regras do app, com testes |
| `App/` | Telas, notificações, calendário e Siri |
| `Shared/` | Código comum ao app e aos widgets |
| `Widget/` | Ilha Dinâmica, tela bloqueada e widgets |
| `UITests/` | Testes de interface no simulador |

## Desenvolvimento

Testar as regras, em qualquer sistema com Swift:

```bash
swift test --package-path Core
```

Abrir no Xcode, em um Mac:

```bash
brew install xcodegen && xcodegen generate && open Rotina.xcodeproj
```

Sem Mac, cada envio para a `main` testa e compila o app no GitHub Actions. Se tudo passar, o instalador sai em [Releases](https://github.com/mateussroque/App-Pessoal/releases/tag/instalador).
