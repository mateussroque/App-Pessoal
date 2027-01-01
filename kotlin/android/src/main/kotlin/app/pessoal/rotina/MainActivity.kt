package app.pessoal.rotina

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.CalendarContract.Instances
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.pessoal.rotina.core.toJson
import app.pessoal.rotina.ui.CalendarEvent
import app.pessoal.rotina.ui.CalendarSource
import app.pessoal.rotina.ui.Fonts
import app.pessoal.rotina.ui.Host
import app.pessoal.rotina.ui.PrumoApp
import app.pessoal.rotina.ui.PrumoTheme
import app.pessoal.rotina.ui.QuietControl
import app.pessoal.rotina.ui.Router
import app.pessoal.rotina.ui.SettingsPage
import app.pessoal.rotina.ui.Sheet
import app.pessoal.rotina.ui.Store
import app.pessoal.rotina.ui.Tab
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val androidFonts = Fonts(
    FontFamily(Font(R.font.text_regular, FontWeight.Normal), Font(R.font.text_medium, FontWeight.Medium),
        Font(R.font.text_semibold, FontWeight.SemiBold), Font(R.font.text_bold, FontWeight.Bold)),
    FontFamily(Font(R.font.display_semibold, FontWeight.SemiBold), Font(R.font.display_bold, FontWeight.Bold)),
)

class MainActivity : ComponentActivity(), Host, CalendarSource {
    override var newsSeen: Int
        get() = getSharedPreferences("app", MODE_PRIVATE).getInt("novidades", 0)
        set(v) = getSharedPreferences("app", MODE_PRIVATE).edit().putInt("novidades", v).apply()
    private var answer: CompletableDeferred<Boolean>? = null
    private val permission = registerForActivityResult(RequestPermission()) { answer?.complete(it) }
    // O resultado pode chegar a uma janela recriada: nada aqui depende do que ela guardava.
    private val save = registerForActivityResult(CreateDocument("application/json")) { uri ->
        if (uri != null) prumo.router.say(if (runCatching { contentResolver.openOutputStream(uri, "wt")!!.use { it.write(prumo.store.data.toJson().toByteArray()) } }.isSuccess)
            "Backup salvo." else "Não consegui salvar o backup.")
    }
    private val open = registerForActivityResult(OpenDocument()) { uri ->
        if (uri != null) prumo.router.backup = runCatching { contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() } }.getOrDefault("")
    }

    private var picked: (String) -> Unit = {}
    private val pick = registerForActivityResult(OpenDocumentTree()) { uri ->
        if (uri != null) {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            picked(uri.toString())
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        drawEdgeToEdge()
        // Girar a tela recria a janela com o mesmo pedido: só vale na primeira vez.
        if (savedInstanceState == null) follow(intent)
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { prumo.sync.watch() } }
        val still = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        setContent { PrumoTheme(androidFonts, reduceMotion = still) { PrumoApp(prumo.store, prumo.router, this) } }
    }

    /** Girar a tela ou anoitecer não recria a janela: o que estava sendo digitado continua. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        drawEdgeToEdge()
    }

    private fun drawEdgeToEdge() {
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        follow(intent)
    }

    override fun onResume() {
        super.onResume()
        prumo.store.refresh()
        prumo.router.resumed++
    }

    override fun onPause() {
        super.onPause()
        voice.stop()
    }

    /** Toque em aviso, widget ou atalho do ícone. */
    private fun follow(intent: Intent) {
        // Vindo da regra do Prumo, nas telas de Não Perturbe do sistema.
        if (intent.action == NotificationManager.ACTION_AUTOMATIC_ZEN_RULE) {
            if (prumo.store.data.onboarded && !prumo.router.editing) { prumo.router.cover = null; prumo.router.sheet = Sheet.Settings(SettingsPage.QUIET) }
            return
        }
        if (intent.action == Intent.ACTION_SEND || intent.action == Intent.ACTION_PROCESS_TEXT) return shared(intent)
        val path = intent.data?.takeIf { it.scheme == "prumo" }?.pathSegments ?: return
        if (flags(intent) || !prumo.store.data.onboarded) return
        val router = prumo.router
        val store = prumo.store
        if (path.firstOrNull() == "agua") return router.say(store.water())
        if (router.editing) return router.say("Salve ou feche a edição antes de sair daqui.")
        router.cover = null
        router.sheet = null
        router.tab = Tab.TODAY
        when (path.firstOrNull()) {
            "foco" -> router.focus(store.data.session != null)
            "tarefas" -> router.tab = Tab.TASKS
            "resumo" -> router.tab = Tab.SUMMARY
            "nova-tarefa" -> { router.tab = Tab.TASKS; router.sheet = Sheet.NewTask }
            "bloco" -> if (path[1] == store.today) router.sheet = Sheet.Block(UUID.fromString(path[2]), path[1])
        }
    }

    /** Texto vindo de outro app: abre a tarefa nova já escrita, para a pessoa conferir e adicionar. */
    private fun shared(intent: Intent) {
        val router = prumo.router
        if (flags(intent) || !prumo.store.data.onboarded) return
        if (router.editing) return router.say("Salve ou feche a edição e compartilhe de novo.")
        val text = (intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT) ?: intent.getCharSequenceExtra(Intent.EXTRA_TEXT))?.toString().orEmpty()
        val draft = taskText(intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty(), text)
        if (draft.isEmpty()) return
        router.cover = null
        router.tab = Tab.TASKS
        router.draft = draft
        router.sheet = Sheet.NewTask
    }

    /** Reaberto pela lista de apps recentes: o pedido antigo não vale mais. */
    private fun flags(intent: Intent) = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0

    // region O que é do Android

    override val device = "celular"
    override val calendar: CalendarSource get() = this
    override val quiet: QuietControl? get() = if (Build.VERSION.SDK_INT >= 29) prumo.quiet else null
    override val sync get() = prumo.sync
    override val folderTip = "No Android, o Google Drive e outras nuvens podem não aparecer na escolha. Nesse caso, use uma pasta do celular que um app como o Syncthing mantenha igual à do computador."
    override fun pickFolder(picked: (String) -> Unit) { this.picked = picked; pick.launch(null) }
    override val voice = AndroidVoice(this) { ask(Manifest.permission.RECORD_AUDIO) }
    override val notificationsOn: Boolean get() = prumo.notifier.allowed

    private suspend fun ask(name: String): Boolean {
        if (checkSelfPermission(name) == PackageManager.PERMISSION_GRANTED) return true
        val wait = CompletableDeferred<Boolean>().also { answer = it }
        permission.launch(name)
        return wait.await()
    }

    override suspend fun askNotifications() {
        if (notificationsOn) return
        val start = System.currentTimeMillis()
        if (Build.VERSION.SDK_INT >= 33 && ask(Manifest.permission.POST_NOTIFICATIONS)) return
        // Resposta imediata = o sistema nem perguntou, porque já foi negado antes.
        if (prumo.store.data.onboarded && System.currentTimeMillis() - start < 400) {
            startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
        }
    }

    override fun saveBackup(store: Store, router: Router) = save.launch("prumo-backup.json")
    override fun openBackup(router: Router) = open.launch(arrayOf("application/json", "application/octet-stream", "text/plain"))
    @Composable override fun OnBack(enabled: Boolean, action: () -> Unit) = BackHandler(enabled, action)

    override suspend fun allow(): Boolean = ask(Manifest.permission.READ_CALENDAR)

    override suspend fun events(from: Instant, to: Instant): List<CalendarEvent> = withContext(Dispatchers.IO) {
        if (checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) return@withContext emptyList()
        val today = from.atZone(ZoneId.systemDefault()).toLocalDate()
        // Um dia de folga na busca: eventos de dia inteiro são gravados no horário de Londres.
        val uri = Instances.CONTENT_URI.buildUpon().appendPath("${from.minusSeconds(86_400).toEpochMilli()}").appendPath("${to.plusSeconds(86_400).toEpochMilli()}").build()
        val columns = arrayOf(Instances.TITLE, Instances.BEGIN, Instances.END, Instances.ALL_DAY, Instances.SELF_ATTENDEE_STATUS)
        buildList {
            contentResolver.query(uri, columns, "${Instances.VISIBLE} = 1", null, Instances.BEGIN)?.use { c ->
                while (c.moveToNext()) {
                    if (c.getInt(4) == Instances.STATUS_CANCELED) continue // recusado pela pessoa
                    val e = CalendarEvent(c.getString(0) ?: "Compromisso", Instant.ofEpochMilli(c.getLong(1)), Instant.ofEpochMilli(c.getLong(2)), c.getInt(3) == 1)
                    val first = e.start.atZone(ZoneOffset.UTC).toLocalDate()
                    val after = e.end.atZone(ZoneOffset.UTC).toLocalDate()
                    if (if (e.allDay) first <= today && after > today else e.start < to && e.end > from) add(e)
                }
            }
        }
    }

    // endregion
}

private val bullet = Regex("^(?:[-*•–]|\\d{1,2}[.)]|\\[[ xX]?])\\s+")

/** Uma linha só, como o campo pede. Uma lista curta, uma coisa por linha, vira "título: item, item". */
internal fun taskText(subject: String, text: String): String {
    val lines = (if (subject.isNotBlank() && !text.startsWith(subject)) "$subject\n$text" else text)
        .lines().map { it.trim().replace(bullet, "") }.filter { it.isNotEmpty() }
    val list = lines.size >= 3 && lines.all { it.length <= 60 && "://" !in it }
    return (if (list) lines[0].trimEnd(':') + ": " + lines.drop(1).joinToString(", ") else lines.joinToString(" ")).take(500)
}
