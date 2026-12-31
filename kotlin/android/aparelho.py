"""Instala o app final em um Android ligado no adb e usa como uma pessoa usaria."""
import os, re, subprocess, sys, time

APP = "app.pessoal.prumo"
TELA = f"{APP}/app.pessoal.rotina.MainActivity"
os.makedirs("aparelho", exist_ok=True)


def adb(*args, check=True):
    return subprocess.run(["adb", *args], check=check, capture_output=True, text=True, timeout=120).stdout


def tela(nome):
    with open(f"aparelho/{nome}.png", "wb") as f:
        f.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], check=True, capture_output=True, timeout=60).stdout)


def espera(oque, teste, segundos=40):
    fim = time.time() + segundos
    while time.time() < fim:
        achado = teste()
        if achado:
            print("ok:", oque, flush=True)
            return achado
        time.sleep(1)
    tela("falha")
    print(adb("logcat", "-d", "-t", "400", check=False)[-12000:])
    sys.exit(f"FALHOU: {oque}")


def acha(texto):
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml", check=False)
    xml = adb("shell", "cat", "/sdcard/ui.xml", check=False)
    m = re.search(rf'(?:text|content-desc)="{re.escape(texto)}"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
    return m and [(int(m[1]) + int(m[3])) // 2, (int(m[2]) + int(m[4])) // 2]


def toca(texto):
    x, y = espera(f"achar “{texto}”", lambda: acha(texto))
    adb("shell", "input", "tap", str(x), str(y))
    time.sleep(1)


def avisos():
    return adb("shell", "dumpsys", "notification", "--noredact")


def dados():
    return adb("shell", "cat", f"/data/data/{APP}/files/rotina.json", check=False).replace(" ", "")


def abre(onde):
    adb("shell", "am", "start", "-W", "-n", TELA, "-d", f"prumo://abrir/{onde}")


adb("root", check=False)
time.sleep(3)
adb("wait-for-device")
adb("install", "-r", "-g", sys.argv[1])
adb("shell", "am", "start", "-W", "-n", TELA)
toca("Continuar")
# O botão tem o mesmo nome nos dois passos: espera a troca de tela, senão o toque cai no meio dela.
espera("chegar em horários e água", lambda: acha("Seus horários e sua água"))
time.sleep(1)
toca("Continuar")
toca("Usar os palpites e revisar")
espera("resumo do dia", lambda: acha("Seu dia ficou assim"))
tela("0-seu-dia")
toca("Continuar")
toca("Começar")
espera("chegar em Hoje", lambda: acha("Resumo"))
time.sleep(2)
tela("1-hoje")

abre("agua")
espera("atalho registra água", lambda: '"ml":250' in dados())
tela("1b-agua")

abre("foco")
toca("Iniciar")
espera("timer na notificação", lambda: "channel=andamento" in avisos())


def silencio():
    return adb("shell", "settings", "get", "global", "zen_mode").strip() != "0"


assert not silencio(), "ninguém pediu silêncio ainda"
toca("Silenciar em Estudo")
time.sleep(2)
tela("2a-permissao")
adb("shell", "cmd", "notification", "allow_dnd", APP)
adb("shell", "am", "force-stop", "com.android.settings")
abre("foco")
espera("timer mostra o silêncio", lambda: acha("Não Perturbe ligado"))
espera("o Android entrou em Não Perturbe", silencio)
print("\n".join(l.strip()[:300] for l in adb("shell", "dumpsys", "notification").splitlines() if "Prumo: Estudo" in l))
toca("Pausar")
espera("na pausa o som volta", lambda: not silencio())
toca("Continuar")
espera("de volta ao foco, silêncio de novo", silencio)
tela("2-timer")
adb("shell", "input", "keyevent", "HOME")
time.sleep(2)
tela("3-inicio-do-celular")
adb("shell", "cmd", "statusbar", "expand-notifications")
time.sleep(2)
tela("4-notificacoes")
fixo = next((r for r in avisos().split("NotificationRecord(") if "channel=andamento" in r), "")
print("Android", adb("shell", "getprop", "ro.build.version.sdk_full").strip(), "| atividade ao vivo:", "PROMOTED_ONGOING" in fixo)
print("\n".join(l.strip()[:200] for l in fixo.splitlines() if re.search(r"flags|romot|ritical", l)))
adb("shell", "cmd", "statusbar", "collapse")

# 26 minutos depois, sem abrir o app
agora = int(adb("shell", "date", "+%s").strip())
adb("shell", "cmd", "alarm", "set-time", str((agora + 26 * 60) * 1000))
espera("aviso de fim do timer", lambda: "tempo concluído" in avisos())
espera("no fim do timer o som volta sozinho", lambda: not silencio())
adb("shell", "cmd", "statusbar", "expand-notifications")
time.sleep(2)
tela("5-fim")
adb("shell", "cmd", "statusbar", "collapse")

adb("reboot")
time.sleep(10)
subprocess.run(["adb", "wait-for-device", "shell", 'while [ "$(getprop sys.boot_completed)" != 1 ]; do sleep 2; done'], check=True, timeout=300)
adb("shell", "input", "keyevent", "82")
espera("despertador volta depois de reiniciar", lambda: "WakeReceiver" in adb("shell", "dumpsys", "alarm"), 120)

quebras = adb("logcat", "-b", "crash", "-d")
if APP in quebras:
    sys.exit("O app quebrou:\n" + quebras)
print("Tudo certo.")
