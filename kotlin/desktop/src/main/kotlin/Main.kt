import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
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
import androidx.compose.ui.window.application
import androidx.compose.ui.window.isTraySupported
import androidx.compose.ui.window.rememberWindowState
import app.pessoal.rotina.core.APP_NAME
import app.pessoal.rotina.core.AppData
import app.pessoal.rotina.core.DayClock
import app.pessoal.rotina.core.Wake
import app.pessoal.rotina.ui.CalendarSource
import app.pessoal.rotina.ui.Effects
import app.pessoal.rotina.ui.Fonts
import app.pessoal.rotina.ui.Host
import app.pessoal.rotina.ui.PrumoApp
import app.pessoal.rotina.ui.PrumoTheme
import app.pessoal.rotina.ui.Router
import app.pessoal.rotina.ui.Store
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.io.RandomAccessFile
import java.time.Duration
import java.time.Instant
import javax.imageio.ImageIO
import kotlin.system.exitProcess
import kotlinx.coroutines.delay

/** Os avisos saem pelo ícone ao lado do relógio, enquanto o app estiver aberto ou recolhido ali. */
class DesktopEffects(private val show: (String, String, Boolean) -> Unit) : Effects {
    private var since = Instant.now()
    var wake by mutableStateOf(Instant.now())
        private set

    override fun deliver(data: AppData, clock: DayClock, now: Instant) {
        Wake.due(data, clock, since, now).forEach { show(it.title, it.body, it.quiet) }
        since = now
    }

    override fun sync(data: AppData, clock: DayClock, now: Instant) { wake = Wake.next(data, clock, now) }
}

object DesktopHost : Host {
    /** Tecla Esc, no lugar do gesto de voltar. */
    val back = ArrayDeque<() -> Unit>()
    override val device = "computador"
    override val notificationsOn = true
    override val calendar: CalendarSource? = null
    override suspend fun askNotifications() = Unit

    override fun saveBackup(json: String) {
        choose(FileDialog.SAVE, "prumo-backup.json")?.writeText(json)
    }

    override fun openBackup(onText: (String?) -> Unit) {
        val file = choose(FileDialog.LOAD, "*.json") ?: return
        onText(runCatching { file.readText() }.getOrNull())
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

fun main() {
    val folder = dataFolder()
    // Dois ao mesmo tempo gravariam um por cima do outro.
    if (RandomAccessFile(File(folder, "aberto.lock"), "rw").channel.tryLock() == null) exitProcess(0)
    val tray = TrayState()
    val effects = DesktopEffects { title, body, quiet ->
        tray.sendNotification(Notification(title, body, if (quiet) Notification.Type.None else Notification.Type.Info))
    }
    val store = Store(File(folder, "rotina.json"), effects)
    val router = Router()
    val icon = ImageIO.read(DesktopHost.javaClass.getResource("/icon.png")).toPainter()

    application {
        var open by remember { mutableStateOf(true) }
        LaunchedEffect(Unit) { store.refresh() }
        LaunchedEffect(effects.wake) {
            // O computador pode dormir no meio: confere o relógio de minuto em minuto.
            while (Instant.now() < effects.wake) delay(Duration.between(Instant.now(), effects.wake).toMillis().coerceIn(50, 60_000))
            store.refresh()
        }
        if (isTraySupported) Tray(icon, tray, APP_NAME, onAction = { open = true }) {
            Item("Abrir o $APP_NAME") { open = true }
            Item("Registrar água") { store.water() }
            Item("Sair") { exitApplication() }
        }
        if (open) Window(
            { if (isTraySupported) open = false else exitApplication() }, rememberWindowState(width = 480.dp, height = 860.dp), title = APP_NAME, icon = icon,
            onPreviewKeyEvent = { e ->
                val action = DesktopHost.back.lastOrNull()
                (e.key == Key.Escape && e.type == KeyEventType.KeyDown && action != null && router.sheet == null).also { if (it) action?.invoke() }
            },
        ) { PrumoTheme(desktopFonts) { PrumoApp(store, router, DesktopHost) } }
    }
}
