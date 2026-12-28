# Mapa do app

Nome provisório: **Meu Dia**. Trocar em `Core/Sources/RotinaCore/AppInfo.swift` e em `APP_NAME` no `project.yml`. O identificador interno (`app.pessoal.rotina`) não deve mudar: o iPhone trataria como outro app e os dados ficariam para trás.

## 1. O que o app faz

| Área | Como funciona |
|---|---|
| **Estudos e treinos** | Blocos na rotina semanal com timer. Treino tem lista de exercícios e descanso de 60 s. |
| **Trabalho** | Blocos de foco e lista de tarefas com prazo, prioridade e horário opcional. |
| **Alimentação** | Refeições com horário e três marcações: feita, fora do plano ou pulada. |
| **Hidratação** | Meta diária. Um toque soma um copo; segurar abre outras quantidades e desfazer. |
| **Dia de ponta a ponta** | Linha do tempo com blocos, compromissos do Calendário e tarefas do dia. |

## 2. Fluxo do dia

1. **Manhã:** no horário de acordar, chega um resumo do dia.
2. **Durante o dia:** a Ilha mostra o bloco atual ou o próximo. O lembrete permite iniciar, marcar ou adiar sem abrir o app.
3. **Em foco:** a Ilha mostra a contagem, com pausar, descanso, +5 min e concluir.
4. **Ao fim do bloco:** se ficou em aberto, o app pergunta uma vez se você conseguiu.
5. **Noite:** 30 min antes de dormir, chega um aviso com o que ficou pendente.

## 3. Uso com uma mão

- As ações frequentes ficam na faixa de baixo, logo acima das abas. O topo só mostra informação.
- Os botões principais têm 56 pt de altura; os checks, 52 pt.
- Em **Mais**, dá para escolher mão direita ou esquerda: os checks mudam de lado.

## 4. Regras

**Dia**
- O dia vira às 04:00. O que você fizer à 01:00 conta para o dia anterior.
- Mudar a rotina vale de hoje em diante; o histórico não é reescrito.

**Progresso**
- Cada bloco vale 1 ponto e a água vale 1, proporcional à meta.
- Refeição fora do plano vale meio ponto. Pulado vale zero.
- Dia bom é 70% ou mais. A sequência conta dias bons seguidos, e o dia de hoje não a quebra antes de acabar.

**Sessões**
- Só uma por vez. Começar outra guarda o tempo da anterior sem marcá-la como feita.
- Tempo pausado não conta. Esquecer o timer ligado não infla o histórico.
- **Concluir** marca o bloco como feito. **Encerrar (X)** guarda só o tempo.

**Notificações**
- Item feito, pulado ou em andamento não toca.
- O lembrete de água conta a partir do último copo, para ao bater a meta e cede a vez a outro aviso a menos de 10 min.
- Água só toca entre acordar e 1 h antes de dormir. Blocos e tarefas tocam no horário que você definir.
- O iOS guarda no máximo 64 avisos por app, cerca de 2 a 3 dias da sua rotina. A fila é refeita a cada ação. Se você sumir por dias, o último aviso pede para abrir o app.

**Ilha Dinâmica**
- Prioridade: sessão, depois bloco atual, depois próximo bloco.
- O iOS encerra a atividade após 8 horas. O app renova quando é aberto depois de 4 horas.
- O app só consegue acender a Ilha quando está aberto, ou por Siri, Atalhos ou botão.

## 5. Integrações

| Integração | Situação |
|---|---|
| Notificações, Ilha Dinâmica, tela bloqueada, widgets | Incluídas |
| Calendário do iPhone | Incluído, só leitura. Traz Google e Outlook se já estiverem no iPhone. |
| Siri, Atalhos e Botão de Ação | Incluídos: água, foco, o que vem agora, nova tarefa e começar o dia |
| Apple Saúde | Fora por enquanto |
| Servidor, login ou nuvem | Não existe. Os dados ficam só no iPhone, com backup manual em arquivo. |

**Automação sugerida:** no app Atalhos, crie *Quando o alarme for desligado → Começar meu dia*, com execução imediata. A ideia é a Ilha acender sem você abrir o app.

## 6. Do código ao iPhone

```
Claude escreve → GitHub testa e compila em um Mac → arquivo Rotina.ipa → AltStore ou Sideloadly no PC → iPhone
```

O passo a passo está em [INSTALAR.md](INSTALAR.md).

## 7. Organização do código

| Pasta | Conteúdo |
|---|---|
| `Core/` | Todas as regras acima, sem interface, com testes |
| `App/` | Telas, notificações, calendário, Siri |
| `Shared/` | O que o app e os widgets compartilham |
| `Widget/` | Ilha Dinâmica, tela bloqueada e widgets |
| `UITests/` | Teste que usa o app no simulador, inclusive a Ilha |

O repositório é **público**. Não coloque aqui dados pessoais nem backups do app.

## 8. Próximas ideias

- Nome definitivo
- Apple Saúde
- Descanso com tempo ajustável e registro de carga no treino
- TestFlight, se você decidir pagar a conta da Apple: acaba a renovação de 7 dias
