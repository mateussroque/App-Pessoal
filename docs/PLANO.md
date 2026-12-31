# Mapa do app

Nome: **Prumo**, de manter o dia no eixo. Fica em `Core/Sources/RotinaCore/AppInfo.swift` e em `APP_NAME` no `project.yml`. O identificador interno (`app.pessoal.rotina`) não deve mudar: o iPhone trataria como outro app e os dados ficariam para trás.

## 1. O que o app faz

| Área | Como funciona |
|---|---|
| **Estudos e treinos** | Blocos na rotina semanal com timer. Treino tem lista de exercícios e descanso ajustável. |
| **Trabalho** | Blocos de foco e lista de tarefas com prazo, prioridade e horário opcional. |
| **Alimentação** | Refeições com horário e três marcações: feita, fora do plano ou pulada. |
| **Hidratação** | Meta diária. Um toque soma um copo; segurar abre outras quantidades e desfazer. |
| **Qualquer outra coisa** | Você cria a atividade, com nome, ícone, cor e se usa timer ou é só marcar. |
| **Dia de ponta a ponta** | Linha do tempo com blocos, compromissos do Calendário e tarefas do dia. |

## 2. Fluxo do dia

**Na primeira vez**, o app pergunta o que entra na sua rotina e quando é cada coisa, com um palpite pronto para cada resposta. No fim, mostra o dia montado. Em **Resumo › Rever minha rotina**, a mesma conversa abre com o que você já tem.

1. **Manhã:** no horário de acordar, chega um resumo do dia.
2. **Durante o dia:** a Ilha mostra o bloco atual ou o próximo. O lembrete permite iniciar, marcar ou adiar sem abrir o app.
3. **Em foco:** a Ilha mostra a contagem, com pausar, descanso, +5 min e concluir.
4. **Ao fim do bloco:** se ficou em aberto, o app pergunta uma vez se você conseguiu. Refeição avisa só na hora.
5. **Noite:** 30 min antes de dormir, chega um aviso com o que ficou pendente. Duas horas antes, **Hoje** já mostra o amanhã.

**Quando o dia sai do plano**
- **Atrasou:** toque no bloco e escolha +30 min, +1 h ou um horário. Vale só naquele dia.
- **Mudou só um dia da semana:** ao salvar em Rotina, escolha entre só aquele dia ou todos.
- **Doente ou viajando:** em Hoje, **Tirar folga** por 1, 3 ou 7 dias. Os blocos somem, os avisos calam e a sequência não quebra.

## 3. Telas e uso com uma mão

| Tela | Para quê |
|---|---|
| **Hoje** | O que está acontecendo, o que vem depois e o que ficou em aberto. O fio de prumo no topo pende quando algo ficou para trás. |
| **Tarefas** | Lista por prazo. O **+** abre com o teclado pronto. |
| **Rotina** | O dia em ordem, com os espaços livres e o que acontece junto. Toque num espaço livre para preencher. |
| **Resumo** | Últimos 7 dias, tempo de foco e ajustes. |

- **Barra "agora":** fica em todas as abas, acima delas. Mostra o bloco atual ou o timer, com iniciar, pausar e somar água.
- **Timer:** abre como uma folha. Arraste para baixo e ele continua na barra e na Ilha.
- **Toque em um bloco** para iniciar, adiar, pular ou editar.
- O topo das telas só informa. As ações frequentes ficam embaixo.
- Em **Resumo › Mão que uso**, os botões mudam de lado.

## 4. Regras

**Dia**
- O dia vira às 04:00. O que você fizer à 01:00 conta para o dia anterior.
- Mudar a rotina vale de hoje em diante; o histórico não é reescrito.

**Progresso**
- Cada bloco vale 1 ponto e a água vale 1, proporcional à meta.
- Refeição fora do plano vale meio ponto. Pulado vale zero.
- Dia bom é 70% ou mais. A sequência conta dias bons seguidos, e o dia de hoje não a quebra antes de acabar.

**Sessões**
- Só uma por vez. Ao começar outra, a anterior vale como feita se o timer tinha chegado ao fim; senão, guarda só o tempo.
- Tempo pausado não conta. Esquecer o timer ligado não infla o histórico: 1 h depois do fim ele se conclui sozinho.
- Pausa esquecida gera um único aviso, 15 min depois.
- Descansar perto do fim do treino soma 5 min.
- **Concluir** marca o bloco como feito. **Encerrar (X)** guarda só o tempo.

- Bloco com mais de 2 h (o expediente) usa rodadas de 50 min. Concluir uma rodada não conclui o bloco; ele fecha quando você marca, ou numa rodada que termine depois do fim.

**Atividades**
- Cada bloco leva uma cópia da sua atividade: apagar da lista não mexe na rotina.
- Mudar nome, ícone ou cor vale em todos os blocos que a usam.
- Duas coisas ao mesmo tempo são normais. O destaque fica com a que começou por último; se começaram juntas, com a mais curta.

**Notificações**
- Item feito, pulado ou em andamento não toca. Água não toca durante o timer.
- "Conseguiu fazer?" chega sem som, e não aparece perto do "Feche o dia".
- O lembrete de água conta a partir do último copo, para ao bater a meta e cede a vez a outro aviso a menos de 10 min.
- Água só toca entre acordar e 1 h antes de dormir. Blocos e tarefas tocam no horário que você definir.
- O iOS guarda no máximo 64 avisos por app, cerca de 2 a 3 dias da sua rotina. A fila é refeita a cada ação. Se você sumir por dias, o último aviso pede para abrir o app.

**Ilha Dinâmica**
- Prioridade: sessão, depois bloco atual, depois próximo bloco.
- Contagem só com o timer ligado. Fora dele, aparece a hora do bloco.
- No meio do treino, os botões são Descanso e Pausar. Concluir aparece no fim ou em pausa, para um toque errado não encerrar tudo.
- Refeição futura não tem botão Feito.
- O iOS encerra a atividade após 8 horas. O app renova quando é aberto depois de 4 horas.
- O app só consegue acender a Ilha quando está aberto, ou por Siri, Atalhos ou botão.

### Foco por atividade

Você escolhe, em **Resumo › Ajustes › Foco por atividade**, quais atividades silenciam o aparelho. Só vale com o timer correndo.

| | iPhone | Android | Windows |
|---|---|---|---|
| O que liga | O Foco que você escolher, por um atalho do app Atalhos | Não Perturbe, uma regra por atividade | Não Perturbe |
| Preparo | Um atalho por atividade, com passo a passo no app | Uma permissão | Nenhum |
| Quem pode avisar | Ajustes do iPhone › Foco | No Prumo: ligações, mensagens e quem insiste | Configurações do Windows |
| Pausar | O Foco continua até a hora prevista | O som volta | O som volta |
| Terminar | Desliga na hora prevista. Ao concluir antes pelo app, ele chama o atalho de novo e o Foco sai em 1 minuto | O som volta | O som volta |

- **Um Não Perturbe que você mesmo ligou continua ligado** no Android e no Windows.
- **iPhone, iniciar pela Ilha:** se a atividade liga o Foco, o botão abre o app, porque o iOS só deixa chamar o atalho com ele aberto. Pela Siri, o Foco não liga.
- **iPhone, concluir pela Ilha antes da hora:** ao abrir o app, ele pergunta se desliga o Foco.
- **Windows:** o sistema não tem um caminho oficial para isso. O Prumo usa a mesma peça da tela de Configurações, e o teste automático confere se ela continua funcionando.

## 5. Integrações

| Integração | Situação |
|---|---|
| Notificações, Ilha Dinâmica, tela bloqueada, widgets | Incluídas |
| Calendário do iPhone | Incluído, só leitura. Traz Google e Outlook se já estiverem no iPhone. |
| Siri, Atalhos e Botão de Ação | Incluídos: água, foco, o que vem agora, nova tarefa e começar o dia |
| Apple Saúde | Fora por enquanto |
| Servidor, login ou nuvem | Não existe. Os dados ficam só no iPhone, com backup manual em arquivo. |

**No Android:** a notificação fixa faz o papel da Ilha, e no Android 16 ou mais novo o timer pode aparecer no alto da tela. Não há fila de 64 avisos: o app marca um despertador por vez e o refaz ao reiniciar o celular. Calendário só para leitura; atalhos ao segurar o ícone.

**No Windows:** os avisos dependem de o Prumo estar aberto, nem que seja só ao lado do relógio. Sem calendário por enquanto.

**Automação sugerida no iPhone:** no app Atalhos, crie *Quando o alarme for desligado → Começar meu dia*, com execução imediata. A ideia é a Ilha acender sem você abrir o app.

## 6. Do código ao iPhone

```
Código → GitHub testa e compila em um Mac → arquivo Prumo.ipa → AltStore ou Sideloadly no PC → iPhone
```

O passo a passo está em [INSTALAR.md](INSTALAR.md). Android e Windows têm instaladores próprios: [INSTALAR-ANDROID-WINDOWS.md](INSTALAR-ANDROID-WINDOWS.md).

## 7. Organização do código

| Pasta | Conteúdo |
|---|---|
| `Core/` | Todas as regras acima, sem interface, com testes |
| `App/` | Telas, notificações, calendário, Siri |
| `Shared/` | O que o app e os widgets compartilham |
| `Widget/` | Ilha Dinâmica, tela bloqueada e widgets |
| `UITests/` | Teste que usa o app no simulador, inclusive a Ilha |
| `kotlin/` | Android e Windows: `core` (regras), `ui` (telas comuns), `android` e `desktop` |

Uma regra que mudar em `Core/` precisa mudar também em `kotlin/core/`. Os testes dos dois lados cobrem os mesmos casos.

O repositório é **público**. Não coloque aqui dados pessoais nem backups do app.

## 8. Próximas ideias

1. **Montar a rotina falando**, com a IA do próprio aparelho, e você confirma antes de salvar
2. **Entrar com Google ou Apple e sincronizar os aparelhos**, opcional

Sem ordem definida:

- Apple Saúde
- Registro de carga no treino
- TestFlight, se você decidir pagar a conta da Apple: acaba a renovação de 7 dias
