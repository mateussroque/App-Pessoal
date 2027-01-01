import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import app.pessoal.rotina.core.*
import app.pessoal.rotina.ui.*
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.util.TimeZone
import kotlin.test.Test
import org.jetbrains.skia.EncodedImageFormat

/** Desenha as telas em arquivos, para conferir o visual sem abrir um aparelho. */
class TelasTest {
    private val out = File("build/telas").apply { mkdirs() }

    private object Silent : Effects {
        override fun deliver(data: AppData, clock: DayClock, now: Instant) = Unit
        override fun sync(data: AppData, clock: DayClock, now: Instant) = Unit
    }

    /** Escolhe a hora do dia pelo fuso. */
    private fun at(minute: Int) {
        val utc = Instant.now().atZone(ZoneOffset.UTC).let { it.hour * 60 + it.minute }
        TimeZone.setDefault(TimeZone.getTimeZone(ZoneOffset.ofTotalSeconds(((minute - utc + 2160) % 1440 - 720) * 60)))
    }

    private fun shot(name: String, dark: Boolean = false, width: Int = 412, height: Int = 892, scale: Float = 1f, data: AppData? = null, prepare: (Store, Router) -> Unit = { _, _ -> }) {
        val store = Store(File.createTempFile("prumo", ".json").apply { delete() }, Silent)
        val now = store.time()
        store.apply { _, clock -> data ?: demoDay(now, clock) }
        val router = Router()
        prepare(store, router)
        val density = 1.5f
        val scene = ImageComposeScene((width * density).toInt(), (height * density).toInt(), Density(density, scale)) {
            PrumoTheme(desktopFonts, dark) { PrumoApp(store, router, DesktopHost) }
        }
        try {
            for (t in 0..60) scene.render(t * 33_000_000L)
            File(out, "$name.png").writeBytes(scene.render(2_100_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes)
        } finally { scene.close() }
    }

    @Test fun hoje() { at(14 * 60 + 10); shot("hoje"); shot("hoje-escuro", dark = true); shot("hoje-fonte", scale = 1.6f); shot("hoje-largo", width = 1000, height = 760) }
    @Test fun noite() { at(20 * 60 + 50); shot("noite") }
    @Test fun inicio() { shot("inicio", data = AppData()) }
    @Test fun contar() {
        val empty: (Store, Router) -> Unit = { _, r -> r.telling = true; r.reviewing = true }
        shot("contar", prepare = empty)
        shot("contar-texto") { s, r -> empty(s, r); r.story = "Acordo às 6 e meia, trabalho das 9 às 18 de segunda a sexta, almoço ao meio-dia, academia segunda, quarta e sexta às 7 da noite, leitura antes de dormir, durmo às 11. Violão" }
        shot("contar-fonte", width = 360, height = 780, scale = 2f, prepare = empty)
    }
    @Test fun abas() {
        at(14 * 60 + 10)
        shot("tarefas") { _, r -> r.tab = Tab.TASKS }
        shot("rotina") { _, r -> r.tab = Tab.ROUTINE }
        DesktopHost.startup = object : app.pessoal.rotina.ui.Switch { override val on = true; override fun turn(on: Boolean) = Unit }
        DesktopHost.mini = DesktopHost.startup
        DesktopHost.anywhere = DesktopHost.startup
        shot("novidades") { _, r -> r.sheet = Sheet.Settings(SettingsPage.NEWS) }
        shot("computador") { _, r -> r.sheet = Sheet.Settings(SettingsPage.INTEGRATIONS) }
        shot("dia-passado") { s, r -> r.sheet = Sheet.Past(s.clock.adding(-1, s.today)) }
        shot("resumo") { _, r -> r.tab = Tab.SUMMARY }
        shot("resumo-escuro", dark = true) { _, r -> r.tab = Tab.SUMMARY }
    }
    @Test fun timer() {
        at(18 * 60 + 5)
        val run: (Store, Router) -> Unit = { s, r -> s.start(s.data.blocks.first { it.title == "Treino" }); s.apply { _, _ -> copy(session = session!!.copy(startedAt = session!!.startedAt.minusSeconds(130))) }; r.focus(true) }
        shot("timer", prepare = run); shot("timer-escuro", dark = true, prepare = run); shot("timer-fonte", scale = 1.6f, prepare = run)
        val over: (Store, Router) -> Unit = { s, r -> s.apply { now, clock -> startSession("Inglês", Category.ESTUDO, 25, now.minusSeconds(1600), clock) }; r.focus(true) }
        shot("timer-fim", prepare = over)
        shot("timer-pausa") { s, r -> over(s, r); s.session(SessionAction.BREAK) }
        shot("timer-pausado") { s, r -> run(s, r); s.session(SessionAction.TOGGLE_PAUSE) }
        shot("barra") { s, r -> run(s, r); r.cover = null }
    }
    /** Letra do sistema no máximo em celular estreito, e celular deitado. */
    @Test fun extremos() {
        at(18 * 60 + 5)
        val treino: (Store, Router) -> Unit = { s, r -> s.start(s.data.blocks.first { it.title == "Treino" }); r.focus(true) }
        val folha: (Store, Router) -> Unit = { s, r -> r.sheet = Sheet.Block(s.data.blocks.first { it.title == "Estudo" }.id, s.today) }
        for ((name, prepare) in listOf("timer" to treino, "folha" to folha, "hoje" to { _, _ -> }, "foco" to { _, r -> r.sheet = Sheet.FocusSetup() },
            "rotina" to { _, r -> r.tab = Tab.ROUTINE }, "editor" to { s, r -> r.cover = Cover.EditBlock(s.data.blocks[1], 3) })) {
            shot("enorme-$name", width = 360, height = 780, scale = 2f, prepare = prepare)
            shot("deitado-$name", width = 892, height = 380, prepare = prepare)
        }
        shot("mensagem-timer") { s, r -> treino(s, r); r.say(s.water()) }
        shot("mensagem-tarefa") { _, r -> r.say("Tarefa concluída.") {} }
    }
    private fun syncing(home: File, on: Boolean): (Store, Router) -> Unit = { s, r ->
        val sync = Sync(File(home, "sincronia.json"), s, "PC") { DiskFolder(it) }
        DesktopHost.sync = sync
        if (on) kotlinx.coroutines.runBlocking {
            File(home, "Prumo").mkdirs()
            File(home, "Prumo/prumo-A.json").writeText(SyncFile("A", "iPhone", s.data).toJson())
            sync.start(home.path, emptyList(), keep = false)
        }
        r.sheet = Sheet.Settings(SettingsPage.SYNC)
    }
    @Test fun folhas() {
        at(14 * 60 + 10)
        shot("bloco") { s, r -> r.sheet = Sheet.Block(s.data.blocks.first { it.title == "Treino" }.id, s.today) }
        shot("refeicao") { s, r -> r.sheet = Sheet.Block(s.data.blocks.first { it.title == "Jantar" }.id, s.today) }
        shot("foco") { _, r -> r.focus(false) }
        shot("nova-tarefa") { _, r -> r.sheet = Sheet.NewTask }
        shot("nova-tarefa-repete") { _, r -> r.draft = "Pagar aluguel todo dia 5"; r.sheet = Sheet.NewTask }
        shot("nova-tarefa-dita") { _, r -> r.draft = "Dentista sexta às 15h"; r.sheet = Sheet.NewTask }
        shot("ferias") { _, r -> r.sheet = Sheet.TimeOff }
        shot("ferias-marcadas", height = 1500) { s, _ -> s.apply { _, clock -> setOff(clock.adding(9, s.today), clock.adding(22, s.today), clock) } }
        shot("copias") { s, r ->
            for (n in 1L..3) { s.file.setLastModified(Instant.now().minusSeconds(n * 86_400).toEpochMilli()); s.apply { now, _ -> addTask("Dia $n", null, now) } }
            r.sheet = Sheet.Settings(SettingsPage.BACKUP)
        }
        shot("ajustes") { _, r -> r.sheet = Sheet.Settings(SettingsPage.HOURS) }
        DesktopHost.quiet = DesktopQuiet(object : QuietHours { override fun get() = QuietHours.OFF; override fun set(profile: String) = true }, File.createTempFile("silencio", ""))
        try {
            shot("windows-foco") { s, r -> s.apply { _, _ -> copy(quiet = mapOf("trabalho" to QuietRule())) }; r.sheet = Sheet.Settings(SettingsPage.QUIET) }
            shot("windows-timer") { s, r -> s.apply { now, clock -> copy(quiet = mapOf("trabalho" to QuietRule())).startSession("Trabalho", Category.TRABALHO, 50, now, clock) }; r.focus(true) }
        } finally { DesktopHost.quiet = null }
        shot("mes") { s, r ->
            s.apply { _, _ -> copy(blocks = blocks.map { if (it.title == "Treino") it.copy(startMinute = 1020) else it }) }
            r.sheet = Sheet.Settings(SettingsPage.MONTH)
        }
        shot("mes-ritmo", height = 2000) { _, r -> r.sheet = Sheet.Settings(SettingsPage.MONTH) }
        val home = File.createTempFile("nuvem", "").apply { delete(); mkdirs() }
        shot("sincronizar", prepare = syncing(home, on = false))
        shot("sincronizando", prepare = syncing(home, on = true))
        DesktopHost.sync = null
        shot("editor") { s, r -> r.cover = Cover.EditBlock(s.data.blocks.first { it.title == "Treino" }, 2) }
        shot("editor-tarefa") { s, r -> r.cover = Cover.EditTask(s.data.tasks.first()) }
        shot("editor-itens") { s, r -> r.cover = Cover.EditTask(s.data.tasks.first { it.items != null }) }
        shot("timer-itens") { s, r -> s.apply { now, clock -> startSession(tasks.first { it.items != null }, Category.TRABALHO, 50, now, clock) }; r.focus(true) }
    }
}
