@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package app.pessoal.rotina.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.pessoal.rotina.core.DayKey
import app.pessoal.rotina.core.RoutineBlock
import app.pessoal.rotina.core.WorkTask
import java.time.Instant
import java.util.UUID

data class CalendarEvent(val title: String, val start: Instant, val end: Instant, val allDay: Boolean)

/** O que cada sistema faz do seu jeito. */
interface Host {
    /** "celular" ou "computador", para os textos. */
    val device: String
    val notificationsOn: Boolean
    /** Pede a permissão ou, se já foi negada, abre os ajustes. */
    suspend fun askNotifications()
    fun saveBackup(store: Store, router: Router)
    /** Entrega o conteúdo em [Router.backup]; não faz nada se a pessoa desistiu. */
    fun openBackup(router: Router)
    /** null = este sistema não tem agenda para ler. */
    val calendar: CalendarSource?
    /** null = este sistema não deixa um app silenciar o aparelho. */
    val quiet: QuietControl?
    /** null = sem sincronização, como nas telas de demonstração. */
    val sync: Sync? get() = null
    /** Pastas de nuvem já presentes neste aparelho: nome → caminho. */
    val cloudFolders: List<Pair<String, String>> get() = emptyList()
    /** O que a pessoa precisa saber antes de escolher a pasta neste aparelho. */
    val folderTip: String? get() = null
    fun pickFolder(picked: (String) -> Unit) = Unit
    /** null = o ditado deste sistema fica fora do app; [voiceTip] diz onde. */
    val voice: Voice?
    val voiceTip: String? get() = null
    /** null = o app não escolhe abrir junto com o aparelho. */
    val startup: Switch? get() = null
    /** O timer numa janelinha por cima dos outros programas. null = este aparelho mostra o timer de outro jeito. */
    val mini: Switch? get() = null
    /** Uma tecla que abre uma tarefa nova com o app fora da vista. null = este aparelho não tem. */
    val anywhere: Switch? get() = null
    /** A última lista de novidades mostrada neste aparelho. */
    var newsSeen: Int get() = NEWS_EDITION; set(_) = Unit
    /** Atalhos do teclado: tecla → o que faz. */
    val shortcuts: List<Pair<String, String>> get() = emptyList()
    /** Gesto ou botão de voltar do sistema. */
    @Composable fun OnBack(enabled: Boolean, action: () -> Unit)
}

/** Algo que se liga e desliga só neste aparelho, sem sincronizar. */
interface Switch {
    val on: Boolean
    fun turn(on: Boolean)
}

interface CalendarSource {
    suspend fun allow(): Boolean
    suspend fun events(from: Instant, to: Instant): List<CalendarEvent>
}

/** O ditado do sistema. */
interface Voice {
    val listening: Boolean
    /** O que impediu de ouvir, já em palavras para a pessoa. */
    val problem: String?
    /** Ouve até [stop]. [heard] recebe o texto inteiro, com [text] na frente, a cada palavra nova. */
    suspend fun start(text: String, heard: (String) -> Unit)
    fun stop()
}

/** O Não Perturbe do sistema. Quem liga e desliga é o [Effects], a cada mudança do timer. */
interface QuietControl {
    val allowed: Boolean
    /** Abre a tela do sistema em que a pessoa dá a permissão. */
    fun ask()
    /** Dá para escolher por aqui quem pode interromper. Senão, só em [openSystem]. */
    val picksPeople: Boolean
    fun openSystem()
}

enum class Tab(val label: String, val icon: ImageVector, val selected: ImageVector) {
    TODAY("Hoje", Icons.Today, Icons.TodayFill),
    TASKS("Tarefas", Icons.Tasks, Icons.Tasks),
    ROUTINE("Rotina", Icons.Routine, Icons.RoutineFill),
    SUMMARY("Resumo", Icons.Summary, Icons.SummaryFill),
}

enum class SettingsPage { HOURS, ALERTS, QUIET, INTEGRATIONS, SYNC, BACKUP, MONTH, NEWS }

/** Folha curta, por cima da tela. */
sealed interface Sheet {
    /** Foco livre ou, com [task], o tempo para trabalhar nela. */
    data class FocusSetup(val task: WorkTask? = null) : Sheet
    data class Block(val id: UUID, val day: DayKey) : Sheet
    data object NewTask : Sheet
    /** Férias com data marcada. */
    data object TimeOff : Sheet
    data class Settings(val page: SettingsPage) : Sheet
    data class Past(val day: DayKey) : Sheet
}

/** Tela cheia, por cima de tudo. */
sealed interface Cover {
    data object Focus : Cover
    data class EditBlock(val block: RoutineBlock, val weekday: Int) : Cover
    data class EditTask(val task: WorkTask) : Cover
}

data class Message(val text: String, val undo: (() -> Unit)? = null)

class Router {
    var tab by mutableStateOf(Tab.TODAY)
    /** A pessoa pediu para rever a rotina inteira. */
    var reviewing by mutableStateOf(false)
    /** A revisão começa pela fala. */
    var telling = false
    var sheet by mutableStateOf<Sheet?>(null)
    var cover by mutableStateOf<Cover?>(null)
    var message by mutableStateOf<Message?>(null)
    /** Arquivo escolhido para restaurar, à espera da confirmação. Vazio = não abriu. */
    var backup by mutableStateOf<String?>(null)
    /** Tarefa em digitação: fica guardada se a folha fechar sem querer. */
    var draft by mutableStateOf("")
    /** O dia que a pessoa está contando. Fica guardado até a rotina ser salva. */
    var story by mutableStateOf("")
    /** Há um editor aberto com algo não salvo. */
    var editing = false
    /** Sobe a cada volta ao app, para reler permissões e agenda. */
    var resumed by mutableIntStateOf(0)

    /** Mensagem curta. A folha aberta sai da frente para ela aparecer, a não ser que haja algo por salvar nela. */
    fun say(text: String, undo: (() -> Unit)? = null) { if (!editing) sheet = null; message = Message(text, undo) }

    /** Timer em andamento vai para a tela cheia; sem timer, escolhe um foco. */
    fun focus(running: Boolean) {
        if (running) { sheet = null; cover = Cover.Focus } else { cover = null; sheet = Sheet.FocusSetup() }
    }
}

val LocalStore = staticCompositionLocalOf<Store> { error("sem Store") }
val LocalRouter = staticCompositionLocalOf<Router> { error("sem Router") }
val LocalHost = staticCompositionLocalOf<Host> { error("sem Host") }

@Composable
fun PrumoApp(store: Store, router: Router, host: Host) {
    CompositionLocalProvider(LocalStore provides store, LocalRouter provides router, LocalHost provides host) {
        LaunchedEffect(Unit) {
            // Quem está chegando agora não precisa saber o que mudou. Quem veio de um aviso vê na próxima vez.
            if (host.newsSeen < NEWS_EDITION && (!store.data.onboarded || router.sheet == null && router.cover == null)) {
                if (store.data.onboarded) router.sheet = Sheet.Settings(SettingsPage.NEWS)
                host.newsSeen = NEWS_EDITION
            }
        }
        Surface(Modifier.fillMaxSize(), color = colors.background) {
            if (!store.data.onboarded || router.reviewing) Onboarding() else Box {
                val cover = router.cover
                val snackbar = remember { SnackbarHostState() }
                router.message?.let { m ->
                    LaunchedEffect(m) {
                        val answer = snackbar.showSnackbar(m.text, if (m.undo != null) "Desfazer" else null,
                            duration = if (m.undo != null) SnackbarDuration.Long else SnackbarDuration.Short)
                        if (answer == SnackbarResult.ActionPerformed) m.undo?.invoke()
                        router.message = null
                    }
                }
                Box(if (cover != null) Modifier.clearAndSetSemantics {} else Modifier) { Main { if (cover == null) SnackbarHost(snackbar) } }
                Covers(cover)
                // Por cima do timer, acima dos botões dele.
                if (cover != null) SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(WindowInsets.safeDrawing.asPaddingValues()).padding(bottom = 148.dp))
                // A folha só sai da tela depois de terminar de descer.
                var shown by remember { mutableStateOf(router.sheet) }
                LaunchedEffect(router.sheet) { router.sheet?.let { shown = it } }
                shown?.let { key(it) { SheetHost(it) { if (shown == it) shown = null } } }
            }
            RestoreDialog()
        }
    }
}

@Composable
private fun Main(snackbar: @Composable () -> Unit) {
    val router = LocalRouter.current
    LocalHost.current.OnBack(router.tab != Tab.TODAY && router.cover == null) { router.tab = Tab.TODAY }

    BoxWithConstraints {
        val wide = maxWidth >= 600.dp
        Row {
            if (wide) NavigationRail(containerColor = colors.surfaceContainer) {
                Tab.entries.forEach { t ->
                    NavigationRailItem(router.tab == t, { router.tab = t }, { TabIcon(t, router.tab == t) }, label = { Text(t.label) })
                }
            }
            Scaffold(
                containerColor = colors.background,
                contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                snackbarHost = snackbar,
                floatingActionButton = { Fab() },
                floatingActionButtonPosition = if (LocalStore.current.data.settings.leftHanded) androidx.compose.material3.FabPosition.Start else androidx.compose.material3.FabPosition.End,
                bottomBar = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().background(Brush.verticalGradient(0f to colors.background.copy(alpha = 0f), .3f to colors.background))) {
                        if (router.tab == Tab.ROUTINE) {
                            var weekday by LocalWeekday.current
                            Weekdays(setOf(weekday), Modifier.widthIn(max = 640.dp).padding(start = 12.dp, end = 12.dp, top = 8.dp)) { weekday = it }
                        }
                        NowBar(Modifier.widthIn(max = 640.dp).padding(horizontal = 12.dp, vertical = 8.dp))
                        if (!wide) NavigationBar(containerColor = colors.surfaceContainer) {
                            Tab.entries.forEach { t ->
                                NavigationBarItem(router.tab == t, { router.tab = t }, { TabIcon(t, router.tab == t) }, label = { FitText(t.label, type.labelMedium) })
                            }
                        }
                    }
                },
            ) { inner ->
                AnimatedContent(router.tab, transitionSpec = { fadeIn(spec()) togetherWith fadeOut(spec()) }) { tab ->
                    when (tab) {
                        Tab.TODAY -> TodayScreen(inner)
                        Tab.TASKS -> TasksScreen(inner)
                        Tab.ROUTINE -> RoutineScreen(inner)
                        Tab.SUMMARY -> SummaryScreen(inner)
                    }
                }
            }
        }
    }
}

private fun spec() = androidx.compose.animation.core.spring<Float>(stiffness = 1600f)

@Composable
private fun TabIcon(t: Tab, selected: Boolean) = Icon(if (selected) t.selected else t.icon, null)

/** Coluna rolável com título, do jeito de todas as abas. */
@Composable
fun Page(title: String?, inner: PaddingValues, extraBottom: androidx.compose.ui.unit.Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(inner), Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 640.dp).padding(horizontal = 16.dp).padding(bottom = extraBottom)) {
            if (title != null) Text(title, Modifier.padding(start = 4.dp, top = 24.dp).semantics { heading() }, style = type.displaySmall)
            content()
        }
    }
}

@Composable
private fun Covers(cover: Cover?) {
    val router = LocalRouter.current
    val slide = MaterialTheme.motionScheme.slowSpatialSpec<androidx.compose.ui.unit.IntOffset>()
    val fade = MaterialTheme.motionScheme.slowEffectsSpec<Float>()
    AnimatedContent(cover, transitionSpec = {
        (slideInVertically(slide) { it / 3 } + fadeIn(fade)) togetherWith (slideOutVertically(slide) { it / 3 } + fadeOut(fade))
    }) { c ->
        if (c != null) Surface(Modifier.fillMaxSize(), color = colors.background) {
            when (c) {
                Cover.Focus -> FocusScreen { router.cover = null }
                is Cover.EditBlock -> BlockEditor(c.block, c.weekday) { router.cover = null }
                is Cover.EditTask -> TaskEditor(c.task) { router.cover = null }
            }
        }
    }
}

@Composable
private fun SheetHost(sheet: Sheet, onGone: () -> Unit) {
    val router = LocalRouter.current
    val state = rememberBottomSheetState(SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))
    LaunchedEffect(router.sheet) { if (router.sheet != sheet) { state.hide(); onGone() } }
    ModalBottomSheet({ if (router.sheet == sheet) router.sheet = null }, sheetState = state, containerColor = colors.surfaceContainerHigh, sheetMaxWidth = 560.dp) {
        when (sheet) {
            is Sheet.FocusSetup -> FocusSetup(sheet.task)
            is Sheet.Block -> BlockSheet(sheet.id, sheet.day)
            Sheet.NewTask -> QuickTask()
            Sheet.TimeOff -> TimeOff()
            is Sheet.Settings -> if (sheet.page == SettingsPage.NEWS) NewsPage() else SettingsSheet(sheet.page)
            is Sheet.Past -> PastSheet(sheet.day)
        }
    }
}

/** Editor de tela cheia: título em cima, Fechar e Salvar ao alcance do polegar. Com algo alterado, fechar pergunta antes. */
@Composable
fun EditorFrame(title: String, dirty: Boolean, canSave: Boolean, onClose: () -> Unit, onSave: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    var asking by remember { mutableStateOf(false) }
    fun close() { if (dirty) asking = true else onClose() }
    val router = LocalRouter.current
    DisposableEffect(dirty) { router.editing = dirty; onDispose { router.editing = false } }
    LocalHost.current.OnBack(true) { close() }
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    Column(Modifier.fillMaxSize().padding(insets), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.weight(1f).widthIn(max = 640.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Text(title, Modifier.padding(start = 4.dp, top = 24.dp).semantics { heading() }, style = type.headlineLarge)
            content()
        }
        Row(Modifier.widthIn(max = 640.dp).padding(16.dp, 12.dp), androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
            RoundButton(Icons.Close, "Fechar") { close() }
            MainButton("Salvar", Modifier.weight(1f), enabled = canSave, onClick = onSave)
        }
    }
    if (asking) OptionsDialog("Descartar as alterações?", null, listOf("Descartar" to onClose), destructive = true) { asking = false }
}
