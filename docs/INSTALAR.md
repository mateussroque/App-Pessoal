# Instalar no iPhone pelo Windows, sem pagar

> **A regra dos 7 dias vale para o app inteiro**, não só para a Ilha Dinâmica. Com Apple ID gratuito, a assinatura vence em 7 dias e o app deixa de abrir até ser renovado. Os dados continuam no iPhone, **desde que você não apague o app**.

## Antes de começar (uma vez)

1. No PC, instale **iTunes** e **iCloud** baixados do site da Apple. As versões da Microsoft Store não servem; se tiver, desinstale antes.
2. Escolha uma ferramenta:
   - **AltStore Classic** (altstore.io): fica no iPhone e tenta renovar sozinha quando o PC está ligado na mesma rede Wi-Fi. É a que recomendo tentar primeiro.
   - **Sideloadly** (sideloadly.io): mais direta, instala arrastando o arquivo.
3. A ferramenta pede seu Apple ID para gerar a assinatura. Se preferir não usar o principal, crie um só para isso.

## Instalar com o AltStore

1. Abra o AltServer no PC, conecte o iPhone por cabo e instale o AltStore nele.
2. Mande o `Rotina.ipa` para o iPhone (Arquivos, iCloud Drive ou e-mail).
3. No AltStore, aba **My Apps**, toque em **+** e escolha o arquivo.
4. Se perguntar sobre **App Extensions**, escolha **manter** (*Keep*). Sem as extensões não há Ilha nem widgets.

## Instalar com o Sideloadly

1. Conecte o iPhone por cabo e arraste o `Rotina.ipa` para o Sideloadly.
2. Informe o Apple ID, deixe a renovação automática ligada e **não** marque a remoção de extensões/plug-ins.
3. Clique em **Start**.

## No iPhone (uma vez)

1. **Ajustes › Geral › VPN e Gerenciamento de Dispositivo**: confie no seu Apple ID.
2. **Ajustes › Privacidade e Segurança › Modo de Desenvolvedor**: ative e reinicie.
3. Abra o app, aceite as notificações e depois as **Atividades ao Vivo**, quando o iPhone perguntar.

## Renovar e atualizar

- O app avisa um dia antes de vencer. A data também aparece em **Mais › Instalação**.
- Para renovar ou instalar uma versão nova, repita a instalação **por cima**, com o **mesmo Apple ID** e a mesma ferramenta.
- Depois de renovar, abra o app uma vez para ele atualizar a data.
- De vez em quando, use **Mais › Backup › Salvar backup**.

## O que testar no primeiro dia

O app foi testado em simulador. A assinatura gratuita só dá para testar no aparelho:

- [ ] Iniciar um timer e ver a contagem na Ilha
- [ ] Pausar pelo botão da Ilha
- [ ] Marcar um item direto na notificação
- [ ] Colocar o widget de água e tocar nele. Se ele mostrar "Abra o app" mesmo depois de abrir, a ferramenta cortou a ligação com o app: tente a outra
- [ ] Pedir à Siri: "Registrar água no Meu Dia"
