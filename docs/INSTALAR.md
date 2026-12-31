# Instalar no iPhone pelo Windows, sem pagar

> **A regra dos 7 dias vale para o app inteiro**, não só para a Ilha Dinâmica. Com Apple ID gratuito, a assinatura vence em 7 dias e o app deixa de abrir até ser renovado. Os dados continuam no iPhone, **desde que você não apague o app**.

## Qual caminho seguir

| Seu computador | Caminho |
|---|---|
| **Windows 11** | [Instalar com o xtool](INSTALAR-XTOOL.md). É o que já foi testado do começo ao fim |
| **Mac** | Abra o projeto no Xcode, como no [README](../README.md#iphone), escolha sua conta em *Signing & Capabilities* e rode no aparelho |
| **Windows 10**, ou se o xtool não funcionar | AltStore ou Sideloadly, abaixo |

> **Erro -20970 no AltServer?** É uma falha conhecida desde 25/12/2026. Use o xtool.

# Com o AltStore ou o Sideloadly

## Antes de começar (uma vez)

1. No PC, instale o **iTunes**, abra e entre com seu Apple ID.
2. Escolha uma ferramenta:
   - **AltStore Classic** (altstore.io): fica no iPhone e tenta renovar sozinha quando o PC está ligado na mesma rede Wi-Fi. O guia oficial diz que o iCloud não é mais necessário; instale-o, pelo site da Apple, só se o AltServer reclamar da falta dele.
   - **Sideloadly** (sideloadly.io): instala arrastando o arquivo. Pede iTunes **e** iCloud baixados do site da Apple, não da Microsoft Store.
3. A ferramenta pede seu Apple ID para gerar a assinatura. Se preferir não usar o principal, crie um só para isso.

## Instalar com o AltStore

1. Baixe o **AltServer** para Windows em altstore.io, extraia o arquivo e rode o `Setup.exe`.
2. Abra o AltServer como administrador e permita o acesso a redes privadas quando o Windows perguntar.
3. Conecte o iPhone por cabo, desbloqueie e toque em **Confiar**. No iTunes, ative a sincronização por **Wi-Fi** do aparelho.
4. No ícone do AltServer, perto do relógio: **Install AltStore** › seu iPhone, e informe o Apple ID.
5. Faça os passos de **No iPhone**, abaixo, para o AltStore abrir.
6. No Safari do iPhone, baixe o `Prumo.ipa` em [Releases](https://github.com/mateussroque/App-Pessoal/releases/tag/instalador).
7. No AltStore, aba **My Apps**, toque em **+** e escolha o arquivo.
8. Se perguntar sobre **App Extensions**, escolha **manter** (*Keep*). Sem as extensões não há Ilha nem widgets.

## Instalar com o Sideloadly

1. Conecte o iPhone por cabo e arraste o `Prumo.ipa` para o Sideloadly.
2. Informe o Apple ID, deixe a renovação automática ligada e **não** marque a remoção de extensões/plug-ins.
3. Clique em **Start**.

## No iPhone (uma vez)

1. **Ajustes › Geral › VPN e Gerenciamento de Dispositivo**: confie no seu Apple ID.
2. **Ajustes › Privacidade e Segurança › Modo de Desenvolvedor**: ative e reinicie.
3. Abra o app, aceite as notificações e depois as **Atividades ao Vivo**, quando o iPhone perguntar.

## Renovar e atualizar

- O app avisa às 19h da véspera e às 9h do dia. Nas últimas 48 horas, **Hoje** mostra o prazo e um botão de backup.
- Para renovar ou instalar uma versão nova, repita a instalação **por cima**, com o **mesmo Apple ID** e a mesma ferramenta.
- Depois de renovar, abra o app uma vez para ele atualizar a data.
- De vez em quando, use **Resumo › Backup**.

## O que testar no primeiro dia

O app foi testado em simulador. A assinatura gratuita só dá para testar no aparelho:

- [ ] Iniciar um timer e ver a contagem na Ilha
- [ ] Pausar pelo botão da Ilha
- [ ] Marcar um item direto na notificação
- [ ] Colocar o widget de água e tocar nele. Se ele mostrar "Abra o app" mesmo depois de abrir, a ferramenta cortou a ligação com o app: tente a outra
- [ ] Central de Controle: segure um espaço vazio › **Adicionar um Controle** › Prumo › **Beber água** e **Timer**
- [ ] Pedir à Siri: "Registrar água no Prumo"
