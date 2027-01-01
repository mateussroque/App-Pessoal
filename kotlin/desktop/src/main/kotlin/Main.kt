import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.toPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Notification
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.TrayState
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.isTraySupported
import androidx.compose.ui.window.rememberWindowState
import app.pessoal.rotina.core.APP_NAME
import app.pessoal.rotina.core.AppData
import app.pessoal.rotina.core.DayClock
import app.pessoal.rotina.core.PlannedNotification
import app.pessoal.rotina.core.Wake
import app.pessoal.rotina.core.quietNow
import app.pessoal.rotina.core.toJson
import app.pessoal.rotina.ui.CalendarSource
import app.pessoal.rotina.ui.Effects
import app.pessoal.rotina.ui.Fonts
import app.pessoal.rotina.ui.Host
import app.pessoal.rotina.ui.NEWS_EDITION
import app.pessoal.rotina.ui.Now
import app.pessoal.rotina.ui.PrumoApp
import app.pessoal.rotina.ui.PrumoTheme
import app.pessoal.rotina.ui.Router
import app.pessoal.rotina.ui.SessionAction
import app.pessoal.rotina.ui.Store
import app.pessoal.rotina.ui.Switch
import app.pessoal.rotina.ui.Sync
import app.pessoal.rotina.ui.DiskFolder
import app.pessoal.rotina.ui.Voice
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.channels.FileLock
import java.time.Duration
import java.time.Instant
import javax.imageio.ImageIO
import javax.swing.JFileChooser
import javax.swing.UIManager
import kotlin.system.exitProcess
import kotlinx.coroutines.delay

/** Os avisos saem pelo ícone ao lado do relógio, enquanto o app estiver aberto ou recolhido ali. */
class DesktopEffects(private val quiet: DesktopQuiet?, private val show: (PlannedNotification) -> Unit) : Effects {
    private var since = Instant.now()
    var wake by mutableStateOf(Instant.now())
        private set

    override fun deliver(data: AppData, clock: DayClock, now: Instant) {
        Wake.due(data, clock, since, now).forEach { n ->
            if (quiet == null || n.quiet || n.kind == PlannedNotification.Kind.WATER) show(n) else quiet.letThrough { show(n) }
        }
        since = now
    }

    /** O que passar o mouse no ícone ao lado do relógio mostra. */
    var status by mutableStateOf(APP_NAME)
        private set

    override fun sync(data: AppData, clock: DayClock, now: Instant) {
        val state = Now.of(data, clock, now)
        status = if (!data.onboarded || state.mode == Now.Mode.FREE) APP_NAME else "${state.title}: ${state.detail}"
        quiet?.sync(data.quietNow(now) != null)
        wake = Wake.next(data, clock, now)
    }
}

object DesktopHost : Host {
    /** Tecla Esc, no lugar do gesto de voltar. */
    val back = ArrayDeque<() -> Unit>()
    override val device = "computador"
    override val notificationsOn = true
    override val calendar: CalendarSource? = null
    override var quiet: DesktopQuiet? = null
    override var sync: Sync? = null
    override var startup: Switch? = null
    override var mini: Switch? = null
    override var anywhere: Switch? = null
    /** null = nas telas de teste, sem onde guardar. */
    var news: File? = null
    override var newsSeen: Int
        get() = news?.let { f -> runCatching { f.readText().toInt() }.getOrDefault(0) } ?: NEWS_EDITION
        set(v) { runCatching { news?.writeText("$v") } }
    override val shortcuts = SHORTCUTS
    override val cloudFolders: List<Pair<String, String>> by lazy {
        val home = System.getProperty("user.home")
        listOf("iCloud Drive" to "$home/iCloudDrive", "OneDrive" to (System.getenv("OneDrive") ?: "$home/OneDrive"), "Google Drive" to "G:/Meu Drive", "Google Drive" to "G:/My Drive")
            .filter { File(it.second).isDirectory }
    }
    override fun pickFolder(picked: (String) -> Unit) {
        val chooser = JFileChooser(System.getProperty("user.home")).apply { fileSelectionMode = JFileChooser.DIRECTORIES_ONLY; dialogTitle = "Pasta para sincronizar" }
        if (chooser.showDialog(null, "Usar esta pasta") == JFileChooser.APPROVE_OPTION) picked(chooser.selectedFile.path)
    }
    override val voice: Voice? = null
    override val voiceTip = "Para falar em vez de digitar, clique no texto e aperte Win + H: é o ditado do Windows."
    override suspend fun askNotifications() = Unit

    override fun saveBackup(store: Store, router: Router) {
        val file = choose(FileDialog.SAVE, "prumo-backup.json") ?: return
        router.say(if (runCatching { file.writeText(store.data.toJson()) }.isSuccess) "Backup salvo." else "Não consegui salvar o backup.")
    }

    override fun openBackup(router: Router) {
        val file = choose(FileDialog.LOAD, "*.json") ?: return
        router.backup = runCatching { file.readText() }.getOrDefault("")
    }

    private fun choose(mode: Int, name: String): File? = FileDialog(null as Frame?, "$APP_NAME: backup", mode)
        .apply { file = name; isVisible = true }.let { d -> d.file?.let { File(d.directory, it) } }

    @Composable override fun OnBack(enabled: Boolean, action: () -> Unit) {
        val current by androidx.compose.runtime.rememberUpdatedState(action)
        androidx.compose.runtime.DisposableEffect(enabled) {
            val run = { current() }
            if (enabled) back.addLast(run)
            onDispose { back.remove(run) }
        }
    }
}

val desktopFonts: Fonts by lazy {
    Fonts(
        FontFamily(Font("font/text_regular.ttf", FontWeight.Normal), Font("font/text_medium.ttf", FontWeight.Medium),
            Font("font/text_semibold.ttf", FontWeight.SemiBold), Font("font/text_bold.ttf", FontWeight.Bold)),
        FontFamily(Font("font/display_semibold.ttf", FontWeight.SemiBold), Font("font/display_bold.ttf", FontWeight.Bold)),
    )
}

private fun dataFolder(): File {
    val base = System.getenv("APPDATA") ?: "${System.getProperty("user.home")}/.local/share"
    return File(base, APP_NAME).apply { mkdirs() }
}

/** Presa enquanto o programa viver: sem esta referência, o sistema soltaria a trava. */
private var lock: FileLock? = null

fun main(args: Array<String>) {
    val hidden = WindowsStartup.HIDDEN in args && isTraySupported
    val folder = dataFolder()
    val call = File(folder, "mostrar")
    // Dois ao mesmo tempo gravariam um por cima do outro: o segundo só pede ao primeiro que apareça.
    lock = RandomAccessFile(File(folder, "aberto.lock"), "rw").channel.tryLock()
    if (lock == null) { if (!hidden) call.writeText(""); exitProcess(0) }
    Files.deleteIfExists(call.toPath())
    val tray = TrayState()
    val windows = System.getProperty("os.name").startsWith("Windows")
    // Só o programa instalado tem um endereço fixo para o Windows abrir.
    DesktopHost.startup = System.getProperty("jpackage.app-path")?.takeIf { windows }?.let { WindowsStartup(it) }
    val mini = FileSwitch(File(folder, "sem-janelinha"))
    DesktopHost.mini = mini
    DesktopHost.news = File(folder, "novidades")
    val asked = mutableIntStateOf(0) // quantas vezes Ctrl + Alt + P foi apertado
    if (windows) DesktopHost.anywhere = GlobalKey(File(folder, "tecla-global")) { asked.intValue++ }
    val quiet = if (windows) DesktopQuiet(WindowsQuietHours, File(folder, "silencio")).takeIf { it.works } else null
    DesktopHost.quiet = quiet
    // Vale também para desligar o computador com o timer correndo.
    quiet?.let { Runtime.getRuntime().addShutdownHook(Thread(it::close)) }
    val effects = DesktopEffects(quiet) { n ->
        tray.sendNotification(Notification(n.title, n.body, if (n.quiet) Notification.Type.None else Notification.Type.Info))
    }
    val store = Store(File(folder, "rotina.json"), effects)
    val router = Router()
    val sync = Sync(File(folder, "sincronia.json"), store, System.getenv("COMPUTERNAME") ?: "Computador") { DiskFolder(it) }
    DesktopHost.sync = sync
    UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()) // só aparece na janela de escolher pasta
    val icon = ImageIO.read(DesktopHost.javaClass.getResource("/icon.png")).toPainter()

    application {
        var open by remember { mutableStateOf(!hidden) }
        var called by remember { mutableIntStateOf(0) }
        val window = rememberWindowState(width = 480.dp, height = 860.dp)
        val small = rememberWindowState(position = WindowPosition(Alignment.TopCenter), width = 300.dp, height = 76.dp)
        fun show() { open = true; window.isMinimized = false; called++ }
        LaunchedEffect(Unit) {
            while (true) {
                if (call.delete()) show()
                delay(500)
            }
        }
        LaunchedEffect(asked.intValue) { if (asked.intValue > 0) { shortcut(Key.N, store, router); show() } }
        LaunchedEffect(Unit) { store.refresh(); sync.watch() }
        LaunchedEffect(effects.wake) {
            // O computador pode dormir no meio: confere o relógio de minuto em minuto.
            while (Instant.now() < effects.wake) delay(Duration.between(Instant.now(), effects.wake).toMillis().coerceIn(50, 60_000))
            store.refresh()
        }
        if (isTraySupported) Tray(icon, tray, effects.status, onAction = ::show) {
            Item("Abrir o $APP_NAME", onClick = ::show)
            Item("Nova tarefa") { shortcut(Key.N, store, router); show() }
            if (store.data.session == null) Item("Iniciar foco") { shortcut(Key.T, store, router); show() }
            store.data.session?.let { Item(if (it.isPaused) "Continuar o timer" else "Pausar o timer") { store.session(SessionAction.TOGGLE_PAUSE) } }
            Item("Registrar água") { store.water() }
            Item("Sair") { exitApplication() }
        }
        if (mini.on && store.data.session != null && (!open || window.isMinimized)) MiniWindow(store, small) { router.focus(true); show() }
        if (open) Window(
            { if (isTraySupported) open = false else exitApplication() }, window, title = APP_NAME, icon = icon,
            onPreviewKeyEvent = { e ->
                val action = DesktopHost.back.lastOrNull()
                when {
                    e.type != KeyEventType.KeyDown -> false
                    e.key == Key.Escape && action != null && router.sheet == null -> { action(); true }
                    // Ctrl + Alt é o AltGr, que digita símbolos.
                    e.isCtrlPressed && !e.isAltPressed && !e.isShiftPressed -> shortcut(e.key, store, router)
                    else -> false
                }
            },
        ) {
            LaunchedEffect(called) { this@Window.window.toFront(); this@Window.window.requestFocus() }
            PrumoTheme(desktopFonts) { PrumoApp(store, router, DesktopHost) }
        }
    }
}
