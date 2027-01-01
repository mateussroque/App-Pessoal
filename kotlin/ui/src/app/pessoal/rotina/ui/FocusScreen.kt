@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)

package app.pessoal.rotina.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import app.pessoal.rotina.core.durationText
import app.pessoal.rotina.core.ActiveSession
import app.pessoal.rotina.core.Category
import app.pessoal.rotina.core.endSession
import app.pessoal.rotina.core.exerciseName
import app.pessoal.rotina.core.hhmm
import app.pessoal.rotina.core.kgText
import app.pessoal.rotina.core.lastLoad
import app.pessoal.rotina.core.LOAD_STEP
import app.pessoal.rotina.core.MAX_LOAD
import app.pessoal.rotina.core.log
import app.pessoal.rotina.core.goalText
import app.pessoal.rotina.core.WorkTask
import app.pessoal.rotina.core.setLoad
import app.pessoal.rotina.core.setItem
import app.pessoal.rotina.core.setTask
import app.pessoal.rotina.core.weekMinutes
import app.pessoal.rotina.core.BREAK_MINUTES
import app.pessoal.rotina.core.startRest
import app.pessoal.rotina.core.startSession
import app.pessoal.rotina.core.stepClock
import app.pessoal.rotina.core.tapStep
import app.pessoal.rotina.core.toggleStep
import java.time.Duration
import java.time.Instant
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Escolher tipo e tempo, sem rolar: as durações mais usadas em um toque e o ajuste fino ao lado. */
@Composable
fun ColumnScope.FocusSetup(task: WorkTask?) {
    val store = LocalStore.current
    val router = LocalRouter.current
    var category by remember { mutableStateOf(if (task == null) Category.ESTUDO else Category.TRABALHO) }
    var minutes by remember { mutableIntStateOf(25) }
    SheetBody(16.dp, {
        MainButton("Iniciar", Modifier.fillMaxWidth(), Icons.Play) {
            store.apply { now, clock -> if (task != null) startSession(task, category, minutes, now, clock) else startSession(category.label, category, minutes, now, clock) }
            router.focus(true)
        }
    }) {
        Text(task?.title ?: "Foco livre", style = type.headlineMedium)
        ActivityCell(category, onlyTimed = true) { category = it }
        store.data.goals[category.id]?.let { goal ->
            Text("${goalText(store.data.weekMinutes(category, store.time(), store.clock), goal)} nesta semana", Modifier.padding(horizontal = 16.dp), style = type.bodyMedium, color = colors.onSurfaceVariant)
        }
        StepperCell(::durationText, minutes, 5..180, 5) { minutes = it }
        Choice(listOf(15, 25, 50, 90), minutes, { "$it min" }) { minutes = it }
    }
}

@Composable
fun FocusScreen(onClose: () -> Unit) {
    val store = LocalStore.current
    LocalHost.current.OnBack(true, onClose)
    // Guarda a última sessão para a tela não piscar vazia enquanto fecha.
    var last by remember { mutableStateOf(store.data.session) }
    val s = store.data.session ?: last ?: return
    LaunchedEffect(store.data.session) { if (store.data.session == null) onClose() else last = store.data.session }
    val now by rememberNow(1000)
    val over = s.isOver(now)
    val rest = s.restEndsAt?.takeIf { it > now }

    BoxWithConstraints(Modifier.fillMaxSize().padding(WindowInsets.safeDrawing.asPaddingValues())) {
        val dial = minOf(300.dp, maxWidth - 64.dp, maxHeight * .45f)
        val pull = rememberPull(onClose)
        Column(Modifier.fillMaxSize().offset { IntOffset(0, pull.offset.roundToInt()) }.nestedScroll(pull), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClose, Modifier.padding(top = 4.dp).size(48.dp)) { Icon(Icons.Down, "Minimizar", tint = colors.onSurfaceVariant) }
                Row(Modifier.padding(top = 8.dp, bottom = if (LocalHost.current.quiet == null) 24.dp else 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    CategoryIcon(s.category)
                    Text(s.title, style = type.headlineSmall)
                }
                QuietChip(s, over)
                Dial(s, now, rest, over, dial)
                Steps(s, now)
                store.data.tasks.firstOrNull { it.id == s.taskID }?.let { t ->
                    Section(modifier = Modifier.widthIn(max = 560.dp).padding(bottom = 16.dp)) {
                        val items = t.items.orEmpty()
                        items.forEachIndexed { i, item ->
                            fun tick() = store.apply { _, _ -> setItem(item.id, t.id, !item.done) }
                            Cell(i, items.size + 1, onClick = ::tick, clickLabel = "Marcar") {
                                Handed(target = { Check(item.text, item.done, accents.of(s.category), onToggle = ::tick) }) { Texts(item.text, muted = item.done) }
                            }
                        }
                        val done = t.doneAt != null
                        fun toggle() = store.apply { now, clock -> setTask(t.id, !done, now, clock) }
                        Cell(items.size, items.size + 1, onClick = ::toggle, clickLabel = "Marcar") {
                            Handed(target = { Check(t.title, done, colors.primary, onToggle = ::toggle) }) { Texts(if (done) "Tarefa concluída" else "Marcar a tarefa como feita", t.note, muted = done) }
                        }
                    }
                }
            }
            Controls(s, over, ending = s.remaining(now) <= 300, onClose)
        }
    }
}

/** Puxar para baixo a partir do topo guarda o timer na barra. */
private class Pull(private val scope: CoroutineScope, private val limit: Float, private val enabled: Boolean, private val onClose: () -> Unit) : NestedScrollConnection {
    var offset by mutableFloatStateOf(0f)

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (offset <= 0f || available.y >= 0f) return Offset.Zero
        val used = maxOf(-offset, available.y)
        offset += used
        return Offset(0f, used)
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (!enabled || source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
        offset += available.y
        return Offset(0f, available.y)
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (offset <= 0f) return Velocity.Zero
        if (offset > limit) onClose() else scope.launch { animate(offset, 0f) { v, _ -> offset = v } }
        return available
    }
}

@Composable
private fun rememberPull(onClose: () -> Unit): Pull {
    val scope = rememberCoroutineScope()
    val limit = with(LocalDensity.current) { 110.dp.toPx() }
    val close by rememberUpdatedState(onClose)
    // No computador, quem rola é a roda do mouse, que não tem soltar.
    val touch = LocalHost.current.device == "celular"
    return remember { Pull(scope, limit, touch) { close() } }
}

/** A onda anda enquanto o tempo corre e se acalma na pausa. */
@Composable
private fun Dial(s: ActiveSession, now: Instant, rest: Instant?, over: Boolean, size: Dp) {
    val color = accents.of(s.category)
    val store = LocalStore.current
    val stroke = with(LocalDensity.current) { Stroke(14.dp.toPx(), cap = StrokeCap.Round) }
    val progress by animateFloatAsState((s.elapsed(now) / s.plannedSeconds).toFloat(), MaterialTheme.motionScheme.defaultEffectsSpec())
    val still = s.isPaused || over
    val clock = clockText(rest?.let { Duration.between(now, it).toMillis() / 1000.0 } ?: s.remaining(now))
    // Preso ao tamanho do anel: com letra grande no sistema, continua cabendo dentro.
    val digits = with(LocalDensity.current) { (size * if (clock.length > 5) .17f else .22f).toSp() }
    Box(Modifier.semantics(mergeDescendants = true) {}, Alignment.Center) {
        CircularWavyProgressIndicator({ progress }, Modifier.size(size), color, color.copy(alpha = .2f), stroke, stroke,
            gapSize = 10.dp, amplitude = { if (still) 0f else .7f }, wavelength = 52.dp, waveSpeed = 12.dp)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(clock,
                style = type.displayLarge.tabular().copy(fontSize = digits, lineHeight = digits), color = if (s.isPaused) colors.onSurfaceVariant else colors.onSurface, maxLines = 1)
            Text(when {
                rest != null -> if (s.isPaused) "Pausa" else "Descanso"
                over -> "Tempo concluído"
                s.isPaused -> "Pausado"
                else -> "Até ${s.endDate.atZone(store.clock.zone).let { hhmm(it.hour * 60 + it.minute) }}"
            }, style = type.titleMedium, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun Steps(s: ActiveSession, now: Instant) {
    val store = LocalStore.current
    val block = store.data.blocks.firstOrNull { it.id == s.blockID } ?: return
    if (block.steps.isEmpty()) return
    val day = store.clock.key(s.startedAt)
    val done = store.data.log(day).stepsDone[block.id].orEmpty()
    val current = if (s.isOver(now)) null else store.data.stepClock(now, store.clock)
    // O tempo do passo acabou com a tela aberta: marca e passa ao próximo na hora.
    LaunchedEffect(current?.remaining == 0.0) { if (current?.remaining == 0.0) store.refresh() }
    var loading by remember { mutableStateOf<String?>(null) }
    Section(modifier = Modifier.widthIn(max = 560.dp).padding(bottom = 16.dp)) {
        block.steps.forEachIndexed { i, step ->
            fun toggle() = store.apply { now, clock -> if (session == null) toggleStep(block.id, i, day) else tapStep(i, now, clock) }
            Cell(i, block.steps.size, onClick = ::toggle, clickLabel = "Marcar") {
                Handed(target = { Check(step, i in done, accents.of(s.category), onToggle = ::toggle) }) {
                    val now = i == current?.index
                    Text(step, Modifier.weight(1f), style = if (now) type.titleMedium else type.bodyLarge, color = if (i in done) colors.onSurfaceVariant else colors.onSurface)
                    if (now) current?.remaining?.let { Text(clockText(it), style = type.titleLarge.tabular(), color = accents.of(s.category)) }
                    val exercise = if (s.category == Category.TREINO) exerciseName(step) else null
                    if (exercise != null) {
                        val used = store.data.log(day).loads[exercise]
                        val last = used ?: store.data.lastLoad(exercise, day)
                        // Cheio: a carga de hoje. Só o texto: a da última vez, para saber por onde começar.
                        if (used != null) FilledTonalButton({ loading = exercise }) { Text(kgText(used), maxLines = 1) }
                        else TextButton({ loading = exercise }) { Text(last?.let(::kgText) ?: "Carga", maxLines = 1) }
                    }
                }
            }
        }
    }
    loading?.let { LoadDialog(it, day) { loading = null } }
}

/** Sem teclado: quatro botões grandes a partir da última carga. */
@Composable
private fun LoadDialog(exercise: String, day: String, onClose: () -> Unit) {
    val store = LocalStore.current
    val today = store.data.log(day).loads[exercise]
    var grams by remember { mutableIntStateOf(store.data.lastLoad(exercise, day) ?: 20_000) }
    AlertDialog(onClose, title = { Text(exercise.replaceFirstChar { it.uppercaseChar() }, style = type.titleLarge) }, text = {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(kgText(grams), Modifier.fillMaxWidth(), style = type.displayMedium.tabular(), textAlign = TextAlign.Center)
            listOf(LOAD_STEP to "2,5", 500 to "0,5").forEach { (step, label) ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(-step to "−$label", step to "+$label").forEach { (change, text) ->
                        SideButton(text, Modifier.weight(1f)) { grams = (grams + change).coerceIn(500, MAX_LOAD) }
                    }
                }
            }
        }
    }, confirmButton = {
        Button({ store.apply { _, _ -> setLoad(exercise, grams, day) }; onClose() }) { Text("Usar") }
    }, dismissButton = {
        TextButton({ if (today != null) store.apply { _, _ -> setLoad(exercise, 0, day) }; onClose() }) { Text(if (today == null) "Cancelar" else "Tirar") }
    })
}

@Composable
private fun Controls(s: ActiveSession, over: Boolean, ending: Boolean, onClose: () -> Unit) {
    val store = LocalStore.current
    val router = LocalRouter.current
    val haptic = LocalHapticFeedback.current
    var discarding by remember { mutableStateOf(false) }
    var resting by remember { mutableStateOf(false) }
    Column(Modifier.widthIn(max = 560.dp).padding(16.dp, 12.dp), Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RoundButton(Icons.Close, "Encerrar sem marcar") { discarding = true }
            // A água fica aqui até a hora de decidir se continua.
            if (ending) SideButton("+5 min", Modifier.weight(1f)) { store.session(SessionAction.EXTEND) }
            else SideButton("${store.data.settings.cupMl} ml", Modifier.weight(1f), Icons.Drop) { haptic.performHapticFeedback(HapticFeedbackType.Confirm); router.say(store.water()) }
            if (over && s.category != Category.TREINO) SideButton("Pausa", Modifier.weight(1f).semantics { contentDescription = "Pausa de $BREAK_MINUTES minutos e mais uma rodada" }) { store.session(SessionAction.BREAK) }
            if (s.category == Category.TREINO && !s.isPaused) RestButton(store.data.settings.restSeconds, Modifier.weight(1f), { resting = true }) { store.session(SessionAction.REST) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!over) SideButton(if (s.isPaused) "Continuar" else "Pausar", Modifier.weight(1f), if (s.isPaused) Icons.Play else Icons.Pause) {
                store.session(SessionAction.TOGGLE_PAUSE)
            }
            MainButton("Concluir", Modifier.weight(1f), Icons.Check) { store.session(SessionAction.FINISH); onClose() }
        }
    }
    if (discarding) OptionsDialog("Encerrar sem marcar como feito?", "O tempo já feito continua no seu histórico.",
        listOf("Encerrar" to { store.apply { now, clock -> endSession(false, now, clock) }; onClose() }), destructive = true) { discarding = false }
    if (resting) OptionsDialog("Descanso de quanto tempo?", null, listOf(30, 60, 90, 120, 180).sortedByDescending { it == store.data.settings.restSeconds }.map { sec ->
        "$sec segundos" to { store.apply { now, _ -> copy(settings = settings.copy(restSeconds = sec)).startRest(sec, now) } }
    }) { resting = false }
}

/** Toque começa o último tempo usado; segurar escolhe outro. */
@Composable
private fun RestButton(seconds: Int, modifier: Modifier, onChoose: () -> Unit, onStart: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    Column(modifier.heightIn(min = 56.dp).clip(CircleShape).background(colors.secondaryContainer)
        .combinedClickable(role = Role.Button, onLongClickLabel = "Escolher outro tempo",
            onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onChoose() }, onClick = onStart)
        .padding(horizontal = 12.dp, vertical = 6.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        FitText("Descanso", type.titleMedium, color = colors.onSecondaryContainer)
        FitText("$seconds segundos", type.labelMedium, color = colors.onSecondaryContainer)
    }
}
