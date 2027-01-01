# Mapa do app

Nome: **Prumo**, de manter o dia no eixo. Fica em `Core/Sources/RotinaCore/AppInfo.swift` e em `APP_NAME` no `project.yml`. O identificador interno (`app.pessoal.rotina`) não deve mudar: o iPhone trataria como outro app e os dados ficariam para trás.

## 1. O que o app faz

| Área | Como funciona |
|---|---|
| **Estudos e treinos** | Blocos na rotina semanal com timer. Treino tem lista de exercícios, carga de cada um e descanso ajustável. |
| **Trabalho** | Blocos de foco e lista de tarefas com prazo, prioridade e horário opcional. |
| **Alimentação** | Refeições com horário e três marcações: feita, fora do plano ou pulada. |
| **Hidratação** | Meta diária. Um toque soma um copo; segurar abre outras quantidades e desfazer. |
| **Qualquer outra coisa** | Você cria a atividade, com nome, ícone, cor e se usa timer ou é só marcar. |
| **Dia de ponta a ponta** | Linha do tempo com blocos, compromissos do Calendário e tarefas do dia. |

## 2. Fluxo do dia

**Na primeira vez**, o app pergunta o que entra na sua rotina e quando é cada coisa, com um palpite pronto para cada resposta. No fim, mostra o dia montado. Em **Resumo › Rever minha rotina**, a mesma conversa abre com o que você já tem. Quem preferir pode contar o dia falando ou escrevendo.

1. **Manhã:** no horário de acordar, chega um resumo do dia. Na segunda, ele conta também como foi a semana: dias bons e tempo de foco.
2. **Durante o dia:** a Ilha mostra o bloco atual ou o próximo. O lembrete permite iniciar, marcar ou adiar sem abrir o app.
3. **Em foco:** a Ilha mostra a contagem, com pausar, descanso, +5 min e concluir.
4. **Ao fim do bloco:** se ficou em aberto, o app pergunta uma vez se você conseguiu. Refeição avisa só na hora.
5. **Noite:** 30 min antes de dormir, chega um aviso com o que ficou pendente. Duas horas antes, **Hoje** já mostra o amanhã.

**Quando o dia sai do plano**
- **Atrasou:** toque no bloco e escolha +30 min, +1 h ou um horário. Vale só naquele dia. Se ele encostar no que vem depois, o app mostra os novos horários e pergunta se empurra o resto também.
- **Ficou para trás:** em Hoje, **Encaixar no resto do dia** põe o que passou da hora nos horários livres. Mostra como fica antes de mudar.
- **Mudou só um dia da semana:** ao salvar em Rotina, escolha entre só aquele dia ou todos.
- **Doente ou viajando:** em Hoje, **Tirar folga** por 1, 3 ou 7 dias, ou com as datas que você escolher, como férias no mês que vem. Na véspera da volta, o app avisa. Os blocos somem, os avisos calam e a sequência não quebra.
- **Feriado:** o app conhece os feriados nacionais, o Carnaval e o Corpus Christi, e avisa na noite anterior. Em Hoje, um toque tira o trabalho daquele dia, sem contar como pulado e sem mudar a semana. Feriados da cidade e do estado ficam por sua conta: use **Tirar folga** ou **Pular hoje**.

## 3. Telas e uso com uma mão

| Tela | Para quê |
|---|---|
| **Hoje** | O que está acontecendo, o que vem depois e o que ficou em aberto. O fio de prumo no topo pende quando algo ficou para trás. |
| **Tarefas** | Lista por prazo. O **+** abre com o teclado pronto. |
| **Rotina** | O dia em ordem, com os espaços livres e o que acontece junto. Toque num espaço livre para preencher. |
| **Resumo** | Últimos 7 dias, tempo de foco, as últimas 4 semanas e ajustes. As 4 semanas mostram quanto de cada bloco você cumpre, e a hora em que costuma começar quando ela foge da marcada; um toque passa o bloco para ela. Toque em um dia para ver o que aconteceu e marcar o que esqueceu. |

- **Barra "agora":** fica em todas as abas, acima delas. Mostra o bloco atual ou o timer, com iniciar, pausar e somar água.
- **Timer:** abre como uma folha. Arraste para baixo e ele continua na barra e na Ilha.
- **Toque em um bloco** para iniciar, adiar, pular ou editar.
- O topo das telas só informa. As ações frequentes ficam embaixo.
- Em **Resumo › Mão que uso**, os botões mudam de lado.

## 4. Regras

**Dia**
- O dia vira às 04:00. O que você fizer à 01:00 conta para o dia anterior.
- **Nota do dia:** duas horas antes de dormir, o Hoje pergunta "Como foi o dia?". É opcional e não conta pontos. As notas ficam no fim das 4 semanas, e dá para escrever ou mudar a de um dia que passou.
- Mudar a rotina vale de hoje em diante; o histórico não é reescrito. Para corrigir um dia que passou, toque nele no Resumo. Um bloco apagado depois aparece como "Bloco apagado" e ainda pode ser marcado.

**Progresso**
- Cada bloco vale 1 ponto e a água vale 1, proporcional à meta.
- Refeição fora do plano vale meio ponto. Pulado vale zero.
- **Objetivo da semana:** em Resumo › Foco nesta semana, toque na atividade e escolha quantas horas quer fazer. Conta o tempo do timer, de segunda a domingo. Não muda os pontos do dia.
- Dia bom é 70% ou mais. A sequência conta dias bons seguidos, e o dia de hoje não a quebra antes de acabar.

**Sessões**
- Só uma por vez. Ao começar outra, a anterior vale como feita se o timer tinha chegado ao fim; senão, guarda só o tempo.
- Tempo pausado não conta. Esquecer o timer ligado não infla o histórico: 1 h depois do fim ele se conclui sozinho.
- Pausa esquecida gera um único aviso, 15 min depois.
- Descansar perto do fim do treino soma 5 min.
- **Passo com tempo:** "Alongar 5 min" ganha contagem própria. Quando acaba, o passo se marca sozinho, avisa e passa ao próximo. Um passo sem tempo espera o toque. O passo da vez aparece também na notificação fixa do Android. Na Ilha aparece só o passo que espera o toque: o que tem tempo próprio acabaria sem ela saber. Séries, como "3x30s", não contam tempo.
- **Carga:** em exercícios com séries, como "Supino 4x10", o botão ao lado mostra a última carga. Toque para ajustar a de hoje. O histórico segue o nome do exercício, mesmo que as séries mudem.
- **Rodadas com pausa:** quando o tempo acaba, toque em Pausa, no timer ou no próprio aviso. São 5 min de descanso e depois mais uma rodada do mesmo tamanho, no mesmo timer. A pausa não conta como foco. No treino, o lugar dela é do Descanso.
- O timer do bloco dura pelo menos a soma dos passos com tempo.
- **Concluir** marca o bloco como feito. **Encerrar (X)** guarda só o tempo.
- Bloco com mais de 2 h (o expediente) usa rodadas de 50 min. Concluir uma rodada não conclui o bloco; ele fecha quando você marca, ou numa rodada que termine depois do fim.

**Atividades**
- Cada bloco leva uma cópia da sua atividade: apagar da lista não mexe na rotina.
- Mudar nome, ícone ou cor vale em todos os blocos que a usam.
- Duas coisas ao mesmo tempo são normais. O destaque fica com a que começou por último; se começaram juntas, com a mais curta.

**Tarefas**
- **Repetir:** escreva "Tirar o lixo toda terça e quinta" ou "Pagar aluguel todo dia 5". Também dá para escolher em **Repetir**, ao editar.
- **Itens:** escreva "Mercado amanhã às 18h: leite, pão e ovos" e cada um ganha o seu círculo, ou adicione ao editar a tarefa. Marcar vale na hora, sem Salvar. Marcar todos não conclui a tarefa. Quando ela se repete, os itens voltam desmarcados.
- **Timer em uma tarefa:** abra a tarefa e toque em Iniciar timer, ou arraste-a para a direita no iPhone. Ela fica na tela do timer, com as anotações, os itens e o círculo para marcar. O fim do tempo não conclui a tarefa, porque pode faltar mais uma rodada.
- A próxima só aparece quando você conclui a atual, sempre em um dia depois de hoje. Quem se atrasou não recebe várias iguais. Desfazer tira a próxima.
- Todo mês no dia 31 vira o último dia nos meses mais curtos e volta ao 31 depois.
- Apagar a tarefa aberta encerra a repetição.
- Apagar, concluir ou mudar de dia mostra **Desfazer** por alguns segundos.
- **Passar para hoje**, em Atrasadas, traz todas de uma vez. Sem a hora, que já passou. As que se repetem ficam onde estão, para não mudar o dia das próximas; concluir a atrasada já cria a próxima certa.

**Quando o dia muda**
- Cada bloco empurrado anda só o necessário: um intervalo livre absorve o atraso. O que já acontecia ao mesmo tempo continua junto.
- O expediente (mais de 2 h) não é empurrado, nem o que já foi marcado.
- Para encaixar, o app respeita os outros blocos, as tarefas com horário, os compromissos do calendário e a hora de dormir. Refeição perdida não volta.

**Notificações**
- Item feito, pulado ou em andamento não toca. Água não toca durante o timer.
- "Feche o dia" diz o que ficou em aberto e como o amanhã começa.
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

### Contar falando ou escrevendo

"Acordo às 6 e meia, trabalho das 9 às 18 de segunda a sexta, natação terça às 7 da noite." O app transforma em blocos e mostra o dia montado para você conferir antes de salvar. O microfone fica na conversa inicial e ao lado do **+** em Rotina.

- **Nada sai do aparelho.** Quem entende o texto são regras do próprio Prumo, em português. No iPhone, a voz só é ouvida se o reconhecimento funcionar dentro dele.
- **Android:** usa o reconhecimento do próprio celular; se ele não existir, o do Google, que pode usar a internet.
- **Windows:** a tecla Windows + H dita em qualquer campo.
- Ao mudar uma rotina pronta, só muda o que você disse. O que faltar vira um palpite, avisado na revisão.
- **Tarefa:** o dia, a hora, a repetição e "urgente" podem ir no texto: "Dentista amanhã às 15h, urgente". Um toque desfaz o que o app entendeu.

### Sincronizar aparelhos

Opcional, em **Resumo › Ajustes › Sincronizar aparelhos**. Você escolhe a mesma pasta da sua nuvem em cada aparelho, no iCloud Drive por exemplo.

- **Sem conta e sem servidor do Prumo.** Cada aparelho grava um arquivo só seu na pasta e lê os dos outros.
- **Vale a mudança mais recente, parte por parte:** marcar o almoço no computador e beber água no celular não se atrapalham. Apagar também conta como mudança.
- **Ao entrar em uma pasta com rotina,** o app pergunta: usar a da pasta ou juntar as duas. Antes, guarda uma cópia da sua.
- **Se dois aparelhos começarem sem se ver,** porque a nuvem demorou, o que começou depois se junta ao primeiro. Atividades de mesmo nome não se repetem.
- **Se um aparelho perder os dados,** a pasta devolve a rotina. Isso não apaga nada nos outros.
- **Fica em cada aparelho:** o timer em andamento, os avisos, a mão usada e quem pode interromper.
- **Quando acontece:** com o app aberto, logo depois de cada mudança e de minuto em minuto. Fechado, o iPhone só sincroniza quando o iOS deixa.
- **Android:** Google Drive e outras nuvens podem não aparecer na escolha da pasta. Nesse caso, é preciso um app que mantenha uma pasta do celular igual à do computador.

## 5. Integrações

| Integração | Situação |
|---|---|
| Notificações, Ilha Dinâmica, tela bloqueada, widgets | Incluídas |
| Calendário do iPhone | Incluído, só leitura. Traz Google e Outlook se já estiverem no iPhone. |
| Siri, Atalhos e Botão de Ação | Incluídos: água, foco, o que vem agora, terminei, nova tarefa, anotar o dia e começar o dia |
| Segurar o ícone do app | Nova tarefa, iniciar foco e beber água |
| Apple Saúde | Fora por enquanto |
| Outros aparelhos | Opcional, por uma pasta da sua nuvem. Sem isso, os dados ficam só no aparelho, com backup em arquivo. O app também guarda sozinho como cada um dos últimos 7 dias de uso terminou, e volta com um toque. |
| Entrar com Google ou Apple | Não existe. O do Google depende de um cadastro seu no Google Cloud; o da Apple, da conta paga de desenvolvedor. |

**No Android:** a notificação fixa faz o papel da Ilha, e no Android 16 ou mais novo o timer pode aparecer no alto da tela. Não há fila de 64 avisos: o app marca um despertador por vez e o refaz ao reiniciar o celular. Calendário só para leitura; atalhos ao segurar o ícone.

**No Windows:** os avisos dependem de o Prumo estar aberto, nem que seja só ao lado do relógio. Sem calendário por enquanto.

**Automação sugerida no iPhone:** no app Atalhos, crie *Quando o alarme for desligado → Começar meu dia*, com execução imediata. A ideia é a Ilha acender sem você abrir o app.

## 6. Do código ao iPhone

```
Código → GitHub testa e compila em um Mac → arquivo Prumo.ipa → xtool no PC → iPhone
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

A comparação com outros apps está em [MERCADO.md](MERCADO.md). Sem ordem definida:

- Entrar com Google, para sincronizar também com o Google Drive no Android
- Apple Saúde
- TestFlight, se você decidir pagar a conta da Apple: acaba a renovação de 7 dias
