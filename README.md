# Prumo

App para organizar a rotina de ponta a ponta com uma mão: estudos, treinos, trabalho, refeições e água. Existe para iPhone, Android e Windows.

## Instalar

É gratuito, sem conta e sem servidor: cada pessoa instala o seu, e os dados ficam no próprio aparelho.

| Aparelho | Baixar | Como instalar | Validade |
|---|---|---|---|
| **Windows** 10 ou 11 | [Prumo.msi](https://github.com/mateussroque/App-Pessoal/releases/download/android-windows/Prumo.msi) | [Abrir o arquivo e seguir](docs/INSTALAR-ANDROID-WINDOWS.md#windows-10-ou-11) | Não vence |
| **iPhone** com iOS 17 ou mais novo | [Prumo.ipa](https://github.com/mateussroque/App-Pessoal/releases/download/instalador/Prumo.ipa) | [Pelo computador, com o seu Apple ID](docs/INSTALAR.md) | Renovar a cada 7 dias |
| **Android** 8 ou mais novo | Em breve | [Abrir o arquivo no celular](docs/INSTALAR-ANDROID-WINDOWS.md#android-80-ou-mais-novo) | Não vence |

O iPhone é o mais trabalhoso: fora da App Store, a Apple exige assinar o app com um Apple ID, e a assinatura gratuita dura 7 dias. Reserve cerca de uma hora na primeira vez.

Achou um problema? [Abra uma issue](https://github.com/mateussroque/App-Pessoal/issues/new). O repositório é público: não envie seu backup nem prints com dados pessoais.

## Recursos

- **Hoje:** linha do tempo com blocos da rotina, compromissos do Calendário e tarefas do dia
- **Sua rotina, do seu jeito:** uma conversa inicial monta o dia, e você cria as atividades que quiser
- **Contar falando:** diga ou escreva como é o seu dia e o app monta a rotina, sem internet
- **Quando atrasa:** empurra o que vem depois e encaixa o que ficou para trás nos horários livres
- **Seu ritmo:** quatro semanas em uma tela, com o que você cumpre e o horário em que costuma começar
- **Esqueceu de marcar?** Abra o dia que passou, corrija, e a sequência se refaz
- **Tarefas:** com data, horário e repetição, tudo no próprio texto: "Pagar aluguel todo dia 5". Com itens para marcar, anotações e um timer só para ela
- **Objetivo da semana:** quantas horas você quer de estudo, treino ou qualquer atividade, com o progresso à vista
- **Nota do dia:** uma linha sobre como foi, guardada no histórico
- **Foco:** timer com pausa, descanso entre séries, carga de cada exercício e passos com tempo próprio
- **Silêncio:** ao iniciar o timer, liga o Foco do iPhone ou o Não Perturbe do Android e do Windows, nas atividades que você escolher
- **Sempre à vista:** contagem ao vivo e botões na Ilha Dinâmica do iPhone ou na notificação fixa do Android, sem abrir o app
- **No Windows:** o timer fica numa janelinha por cima dos outros programas. O Prumo abre junto com o computador, se você quiser, e tem atalhos de teclado
- **Notificações:** marcar, adiar ou iniciar direto no aviso; o que já foi feito não toca
- **Água:** um toque por copo, com lembrete contado a partir do último
- **Widgets** do que vem agora, da água, das tarefas e da semana no iPhone e no Android; **Siri e Atalhos** no iPhone
- **Água e timer a um toque** na Central de Controle do iPhone (iOS 18 ou superior), que também servem na tela bloqueada e no botão de Ação, e nas Configurações rápidas do Android
- **Cópias automáticas:** o app guarda como cada um dos últimos 7 dias terminou, para voltar atrás se algo der errado
- **Texto de qualquer app vira tarefa** no Android: em Compartilhar ou no menu de quem seleciona um trecho, escolha "Criar tarefa no Prumo"
- **Vários aparelhos:** opcional, por uma pasta da sua própria nuvem
- **Privacidade:** sem login e sem servidor; os dados ficam no aparelho e, se você quiser, na sua nuvem

## Documentação

- [Mapa do app: fluxo, regras e integrações](docs/PLANO.md)
- [Comparação com outros apps](docs/MERCADO.md)
- Instalação: [iPhone](docs/INSTALAR.md), [Android e Windows](docs/INSTALAR-ANDROID-WINDOWS.md)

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

## Licença

[MIT](LICENSE): pode usar, copiar e modificar, mantendo o aviso de autoria. No Android e no Windows, a fonte Google Sans Flex segue a [licença dela](kotlin/ui/FONT-LICENSE.txt), e os ícones Material Symbols, a Apache 2.0.
