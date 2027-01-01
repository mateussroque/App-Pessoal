# Instalar no Android e no Windows

Os instaladores saem em [Releases › Prumo para Android e Windows](https://github.com/mateussroque/App-Pessoal/releases/tag/android-windows). Os dois são gratuitos e não vencem. O do Android ainda não foi publicado: falta a [chave de assinatura](#para-quem-mantém-o-projeto-a-chave-do-android).

Cada aparelho guarda os próprios dados. Para levar tudo de um para outro, use **Resumo › Backup**; o arquivo do iPhone também abre aqui.

## Android (8.0 ou mais novo)

1. No celular, baixe o `Prumo.apk` e abra o arquivo.
2. Se o Android pedir, permita que o navegador instale apps.
3. Abra o Prumo e aceite as **notificações**.

**Se o Android bloquear por "desenvolvedor não verificado":** desde 30/09/2026, no Brasil, apps de fora da Play Store passam por essa verificação. Para uso próprio, o celular oferece um caminho avançado nas configurações, com uma espera única de 24 horas.

**Se os avisos atrasarem:** em Configurações › Apps › Prumo › Bateria, escolha **Sem restrições**. Algumas marcas, como Xiaomi e Samsung, fecham apps para economizar bateria.

**Widgets:** segure um espaço vazio da tela inicial › Widgets › Prumo.

**Configurações rápidas:** puxe o topo da tela duas vezes, toque no lápis e arraste **Beber água** e **Timer do Prumo** para cima.

**Atualizar:** baixe o novo `Prumo.apk` e abra por cima. Os dados ficam. Não desinstale antes, porque isso apaga tudo.

## Windows (10 ou 11)

1. Baixe o `Prumo.msi` e abra.
2. Se aparecer "O Windows protegeu o computador", clique em **Mais informações › Executar assim mesmo**. O aviso aparece porque o instalador não tem assinatura paga.
3. Abra o **Prumo** pelo menu Iniciar.

Os avisos só chegam com o Prumo aberto. Ao fechar a janela, ele continua ao lado do relógio. Para não depender de lembrar, ligue **Resumo › No computador › Abrir com o Windows**. A mesma tela mostra os atalhos do teclado.

Na mesma tela, ligue **Nova tarefa de qualquer programa** para abrir uma tarefa nova com **Ctrl + Alt + P**, mesmo com o Prumo recolhido.

Com um timer ligado e o Prumo fechado ou minimizado, a contagem fica numa janelinha por cima dos outros programas. Arraste para mudar de lugar, clique para abrir o timer. Dá para desligar em **No computador › Timer sempre à vista**.

## Para quem mantém o projeto: a chave do Android

O Android só aceita uma atualização assinada com a mesma chave. Ela não fica no repositório, que é público. Sem a chave, o GitHub testa o app, mas não publica o APK.

Em **Settings › Secrets and variables › Actions › New repository secret**, crie:

| Nome | Valor |
|---|---|
| `PRUMO_KEYSTORE_BASE64` | o arquivo da chave em base64 |
| `PRUMO_KEYSTORE_PASSWORD` | a senha da chave |

Guarde uma cópia dos dois fora do GitHub. Se a chave se perder, será preciso desinstalar o app e restaurar o backup para continuar atualizando.
