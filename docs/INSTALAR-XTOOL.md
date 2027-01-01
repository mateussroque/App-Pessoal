# Instalar no iPhone pelo Windows com o xtool

É o caminho recomendado no Windows 11, porque o AltStore falha no login com o erro **-20970** desde 25/12/2026. O [xtool](https://github.com/xtool-org/xtool) é gratuito e de código aberto, e a versão 1.27.0 traz uma [correção para esse erro](https://github.com/xtool-org/xtool/pull/569).

O xtool só vai **instalar o `Prumo.ipa` pronto**. Não é preciso baixar o Xcode nem montar o projeto no PC.

> **O que já foi testado:** o caminho inteiro, em 30/12/2026, num Windows 11 com Ubuntu 24.04 e xtool 1.27.0. O Prumo instalou e abriu no iPhone. A renovação de 7 dias e o plano B ainda não.

## Antes de começar

- **iTunes** instalado e reconhecendo o iPhone pelo cabo.
- Um **Apple ID secundário**, com verificação em duas etapas. O login gratuito usa um caminho não oficial da Apple. Não é preciso trocar a conta do iPhone.
- **Windows 11** atualizado (22H2 ou mais novo). No Windows 10, use o [plano B](#plano-b-ligação-pelo-windows-10) no passo 2.

## 1. Instalar o Linux do Windows (WSL)

Abra o **PowerShell como administrador** e rode:

```powershell
wsl --install -d Ubuntu-24.04
```

Se aparecer `ERROR_ALREADY_EXISTS`, o Ubuntu já está instalado: abra com `wsl -d Ubuntu-24.04` e siga.

Reinicie o PC se ele pedir. Abra o **Ubuntu** no menu Iniciar e crie um usuário e uma senha. A senha não aparece enquanto você digita.

## 2. Deixar o Linux enxergar o iPhone

No PowerShell comum, abra o arquivo de configuração:

```powershell
notepad "$env:USERPROFILE\.wslconfig"
```

Se o Bloco de Notas perguntar, crie o arquivo. Cole isto e salve. Se já houver um trecho `[wsl2]`, acrescente só a segunda linha dentro dele:

```ini
[wsl2]
networkingMode=mirrored
```

Reinicie o WSL e abra o Ubuntu de novo:

```powershell
wsl --shutdown
```

## 3. Instalar o xtool

Daqui em diante, tudo é na janela do **Ubuntu**.

O xtool precisa do `zip` e do `unzip`, que nem sempre vêm no Ubuntu:

```bash
sudo apt update && sudo apt install -y zip unzip
```

```bash
curl -fL -o xtool https://github.com/xtool-org/xtool/releases/download/1.27.0/xtool-x86_64.AppImage
```

Confira se o arquivo chegou inteiro. A resposta deve ser `xtool: OK`:

```bash
echo "7cab2f13ae19225909b64b3a82db4018f360ce54dd75f59de6865e64ea025ef3  xtool" | sha256sum -c
```

```bash
chmod +x xtool && sudo mv xtool /usr/local/bin/
```

Dois ajustes: um para o xtool abrir no WSL, outro para ele usar o iPhone ligado no Windows.

```bash
echo 'export APPIMAGE_EXTRACT_AND_RUN=1 USBMUXD_SOCKET_ADDRESS=127.0.0.1:27015' >> ~/.bashrc && source ~/.bashrc
```

## 4. Conferir o iPhone

Ligue o iPhone no cabo, **desbloqueie** e toque em **Confiar**. Depois:

```bash
xtool devices
```

O nome do iPhone deve aparecer. **Se não aparecer, pare aqui**: sem isso, o resto não funciona. Veja [Se der errado](#se-der-errado).

## 5. Entrar com o Apple ID

```bash
xtool auth login --mode password
```

Digite o Apple ID secundário, a senha e o código que a Apple enviar. Digite a senha só aqui, nunca numa conversa ou num arquivo. **Se der erro, não fique repetindo**: muitas tentativas podem bloquear a conta.

## 6. Instalar o Prumo

```bash
curl -fL -o Prumo.ipa https://github.com/mateussroque/App-Pessoal/releases/download/instalador/Prumo.ipa
```

```bash
xtool install Prumo.ipa
```

Mantenha o iPhone desbloqueado até aparecer `Successfully installed!`. Se ele avisar que vai revogar certificados, pode aceitar, desde que esse Apple ID não seja usado para instalar outros apps.

Depois, no iPhone:

1. **Ajustes › Geral › VPN e Gerenciamento de Dispositivo**: confie no Apple ID usado.
2. **Ajustes › Privacidade e Segurança › Modo de Desenvolvedor** (no fim da tela; só aparece depois de instalar): ative e reinicie. Ao voltar, desbloqueie, toque em **Ativar** e digite o código do iPhone.
3. Abra o Prumo, aceite as notificações e espere um ou dois minutos antes de usar os botões da Ilha.

Siga então a lista de [o que testar no primeiro dia](INSTALAR.md#o-que-testar-no-primeiro-dia).

## Renovar a cada 7 dias

O xtool **não renova sozinho**. O Prumo avisa na véspera. Use sempre o **mesmo Apple ID** e **não apague o app**, para manter seus dados.

Uma vez só, crie o atalho `prumo` no Ubuntu:

```bash
echo 'prumo() { curl -fL -o /tmp/Prumo.ipa https://github.com/mateussroque/App-Pessoal/releases/download/instalador/Prumo.ipa && xtool install /tmp/Prumo.ipa; }' >> ~/.bashrc && source ~/.bashrc
```

Toda semana, ligue o iPhone no cabo, desbloqueie, abra o Ubuntu e rode:

```bash
prumo
```

Ele baixa a versão mais nova e instala por cima. Depois, abra o Prumo uma vez para ele atualizar a data.

## Se der errado

| O que aparece | O que fazer |
|---|---|
| `xtool devices` não mostra nada | Abra o iTunes e veja se ele reconhece o iPhone. Desbloqueie o aparelho, troque o cabo ou a porta e confira o passo 2 |
| `muxError` | O Linux não alcançou o iTunes. Refaça o passo 2 ou use o plano B |
| Erro `-20970` ou `-29004` | Confira se `xtool --version` mostra 1.27.0 ou mais nova. Se mostrar, pare e procure ajuda antes de tentar de novo |
| Pede login de novo | A sessão venceu. Repita o passo 5 |

## Plano B: ligação pelo Windows 10

Use só se o passo 2 não funcionar. No Ubuntu, descubra o endereço do Windows. É o número depois de `via`:

```bash
ip route list default
```

No **PowerShell como administrador**, troque `ENDERECO` por esse número nos dois comandos:

```powershell
netsh interface portproxy add v4tov4 listenaddress=ENDERECO listenport=27015 connectaddress=127.0.0.1 connectport=27015
```

```powershell
New-NetFirewallRule -DisplayName "xtool iPhone" -Direction Inbound -Protocol TCP -LocalPort 27015 -LocalAddress ENDERECO -Action Allow
```

De volta ao Ubuntu, também trocando `ENDERECO`:

```bash
export USBMUXD_SOCKET_ADDRESS=ENDERECO:27015
```

Continue do passo 4. O endereço pode mudar quando o PC reinicia. Para desfazer, no PowerShell como administrador:

```powershell
netsh interface portproxy delete v4tov4 listenaddress=ENDERECO listenport=27015
```

```powershell
Remove-NetFirewallRule -DisplayName "xtool iPhone"
```

Baseado no [relato de quem já usou](https://github.com/xtool-org/xtool/issues/19#issuecomment-2898986718).
