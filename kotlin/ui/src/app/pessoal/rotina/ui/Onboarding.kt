package app.pessoal.rotina.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import app.pessoal.rotina.core.APP_NAME
import app.pessoal.rotina.core.Category
import app.pessoal.rotina.core.DayClock
import app.pessoal.rotina.core.DaySlot
import app.pessoal.rotina.core.RoutineBlock
import app.pessoal.rotina.core.Settings
import app.pessoal.rotina.core.StarterTopic
import app.pessoal.rotina.core.customSuggestion
import app.pessoal.rotina.core.dayPlan
import app.pessoal.rotina.core.hearRoutine
import app.pessoal.rotina.core.hearing
import app.pessoal.rotina.core.over
import app.pessoal.rotina.core.question
import app.pessoal.rotina.core.replay
import app.pessoal.rotina.core.startRoutine
import app.pessoal.rotina.core.starterTopics
import app.pessoal.rotina.core.suggestions
import java.util.UUID
import kotlinx.coroutines.launch

private sealed interface Step {
    data object Choose : Step
    /** Fora da sequência: quem conta o dia pula direto para a conferência. */
    data object Tell : Step
    data object Hours : Step
    /** Pela atividade, que não muda quando a pessoa troca o nome dela. */
    data class Topic(val id: String) : Step
    data object Meals : Step
    data object Review : Step
    data object Permission : Step
}

/** Algo que dá para escolher na conversa. */
private data class Topic(val id: String, val blocks: List<RoutineBlock>, val chosen: Boolean, val touched: Boolean = false) {
    val first get() = blocks.first()
    val title get() = first.title
    val isMeal get() = first.category == Category.REFEICAO
}

/** A conversa: o que faz parte do dia e, para cada coisa, quando é. Serve para começar e para rever depois. */
@Composable
fun Onboarding() {
    val store = LocalStore.current
    val host = LocalHost.current
    val router = LocalRouter.current
    val scope = rememberCoroutineScope()
    val opened = remember { store.data }
    val review = opened.onboarded
    var step by remember { mutableStateOf(if (router.telling) Step.Tell else Step.Choose) }
    val spoken = remember(router.story) { hearRoutine(router.story, store.data.settings).let { if (review) it.over(store.data.blocks) else it } }
    var guessed by remember { mutableStateOf(emptyList<String>()) }
    var settings by remember { mutableStateOf(store.data.settings) }
    var topics by remember {
        // O que já é da rotina não muda sozinho com a hora de acordar.
        mutableStateOf(store.data.starterTopics().map { Topic(it.title, it.blocks, it.chosen, touched = review && it.chosen) })
    }
    var weekday by remember { mutableIntStateOf(2) }
    var naming by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Topic?>(null) }

    val chosen = topics.filter { it.chosen }
    val steps = buildList {
        add(Step.Choose); add(Step.Hours)
        chosen.forEach { if (!it.isMeal) add(Step.Topic(it.id)) else if (Step.Meals !in this) add(Step.Meals) }
        add(Step.Review)
        if (!review) add(Step.Permission)
    }
    val index = steps.indexOf(step).coerceAtLeast(0)
    val routine = chosen.flatMap { it.blocks }
    val last = index == steps.lastIndex
    fun close() { host.voice?.stop(); router.telling = false; router.reviewing = false }
    fun back() { host.voice?.stop(); if (index > 0) step = steps[index - 1] else if (step == Step.Tell && !router.telling) step = Step.Choose else close() }
    host.OnBack(index > 0 || step == Step.Tell || review, ::back)

    fun edit(t: Topic, blocks: List<RoutineBlock>) { topics = topics.map { if (it.id == t.id) it.copy(blocks = blocks, touched = true) else it } }

    fun hours(new: Settings) {
        settings = new
        // O que a pessoa ainda não mexeu acompanha a hora de acordar.
        val fresh = suggestions(new.wakeMinute, new.sleepMinute).associateBy { it.title }
        topics = topics.map { t -> fresh[t.id]?.takeIf { !t.touched }?.let { t.copy(blocks = listOf(it)) } ?: t }
    }

    fun addOwn(a: Category) {
        val known = topics.find { it.title.equals(a.label, ignoreCase = true) }
        val t = known?.copy(chosen = true) ?: Topic(a.id, listOf(customSuggestion(a)), chosen = true)
        topics = if (known == null) topics + t else topics.map { if (it.id == t.id) t else it }
        // Lembrou no fim da conversa: pergunta já.
        if (step == Step.Review) step = if (t.isMeal) Step.Meals else Step.Topic(t.id)
    }

    fun told() {
        host.voice?.stop()
        val s = settings.copy(waterGoalMl = spoken.waterMl ?: settings.waterGoalMl, cupMl = spoken.cupMl ?: settings.cupMl)
        hours(s.copy(wakeMinute = spoken.wake ?: s.wakeMinute, sleepMinute = spoken.sleep ?: s.sleepMinute))
        val before = topics.associateBy { it.title }
        topics = topics.map { StarterTopic(it.title, it.blocks, it.chosen) }.hearing(spoken, review).map { t ->
            before[t.title]?.let { it.copy(blocks = t.blocks, chosen = t.chosen, touched = it.touched || it.blocks != t.blocks) } ?: Topic(t.title, t.blocks, chosen = true, touched = true)
        }
        guessed = spoken.guessed
        step = Step.Review
    }

    fun next() {
        if (!last) { step = steps[index + 1]; return }
        scope.launch {
            if (!review) host.askNotifications()
            store.apply { now, _ -> replay(opened, opened.startRoutine(routine, settings, now)) }
            router.story = ""
            close()
        }
    }

    Column(Modifier.fillMaxSize().padding(WindowInsets.safeDrawing.asPaddingValues()), horizontalAlignment = Alignment.CenterHorizontally) {
        // O fio vai se aprumando conforme a rotina toma forma.
        Plumb(minOf(2, (steps.size - index) / 2), Modifier.padding(top = 24.dp))
        AnimatedContent(step, Modifier.weight(1f).widthIn(max = 560.dp)) { shown ->
            // Conteúdo curto encosta embaixo, perto do polegar; se não couber, rola.
            Box(Modifier.fillMaxSize(), Alignment.BottomCenter) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 12.dp)) {
                    when (shown) {
                        Step.Choose -> {
                            store.problem?.let { Text(it, color = colors.error) }
                            Title("O que entra na sua rotina?", "Marque tudo o que faz parte do seu dia. Depois pergunto os horários.")
                            Section { NavCell(Icons.Mic, "Contar falando", "Diga como é o seu dia e eu monto a rotina", 0, 1) { step = Step.Tell } }
                            Column(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) {
                                (topics + null).chunked(2).forEach { pair ->
                                    Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
                                        pair.forEach { t ->
                                            if (t == null) Tile(null, "Outra atividade", false, Modifier.weight(1f)) { naming = true }
                                            else Tile(t.first.category, t.title, t.chosen, Modifier.weight(1f)) { topics = topics.map { if (it.id == t.id) it.copy(chosen = !it.chosen) else it } }
                                        }
                                        if (pair.size == 1) Box(Modifier.weight(1f))
                                    }
                                }
                            }
                            if (!review) TextButton({ host.openBackup(router) }, Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp)) { Text("Já uso o $APP_NAME: restaurar backup") }
                        }
                        Step.Tell -> Tell(router.story, spoken) { router.story = it }
                        Step.Hours -> {
                            Title("Seus horários e sua água", "Os avisos de água só tocam nesse intervalo.")
                            Section {
                                TimeCell("Acordo às", settings.wakeMinute, 0, 4) { hours(settings.copy(wakeMinute = maxOf(DayClock.CUTOFF_MINUTE, it))) }
                                TimeCell("Durmo às", settings.sleepMinute, 1, 4) { hours(settings.copy(sleepMinute = it)) }
                                GoalCell(settings.waterGoalMl, 2, 4) { settings = settings.copy(waterGoalMl = it) }
                                CupCell(settings.cupMl, 3, 4) { settings = settings.copy(cupMl = it) }
                            }
                        }
                        is Step.Topic -> topics.find { it.id == shown.id }?.let { t ->
                            Title(question(t.first), "Deixei um palpite. Mude o que for diferente.")
                            t.blocks.forEachIndexed { i, b ->
                                fun set(new: RoutineBlock) = edit(t, t.blocks.toMutableList().also { it[i] = new })
                                val rows = if (t.blocks.size > 1) 3 else 2
                                Weekdays(b.weekdays, Modifier.padding(top = 20.dp, bottom = 8.dp)) { set(b.copy(weekdays = if (it in b.weekdays) b.weekdays - it else b.weekdays + it)) }
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    TimeCell("Início", b.startMinute, 0, rows) { set(b.copy(startMinute = it)) }
                                    TimeCell("Fim", b.endMinute, 1, rows) { set(b.endingAt(it)) }
                                    if (rows == 3) Cell(2, 3, onClick = { edit(t, t.blocks - b) }) { Text("Tirar este horário", style = type.bodyLarge, color = colors.error) }
                                }
                            }
                            Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.SpaceBetween) {
                                TextButton({ edit(t, t.blocks + t.blocks.last().let { it.copy(id = UUID.randomUUID(), startMinute = (it.endMinute + 60) % 1440) }) }) { Text("+ Outro horário") }
                                if (!t.first.category.isBuiltIn) TextButton({ editing = t }) { Text("Ícone, cor e timer") }
                            }
                        }
                        Step.Meals -> {
                            Title("A que horas você come?", "Pode ser junto com outra coisa, como trabalhar.")
                            val meals = chosen.filter { it.isMeal }.flatMap { t -> t.blocks.map { t to it } }
                            Section {
                                meals.forEachIndexed { i, (t, b) ->
                                    val name = if (t.blocks.size == 1) b.title else "${b.title}, ${weekOrder.filter { it in b.weekdays }.joinToString(" ") { shortWeekday(it) }}"
                                    TimeCell(name, b.startMinute, i, meals.size) { m -> edit(t, t.blocks.map { if (it.id == b.id) it.copy(startMinute = m) else it }) }
                                }
                            }
                        }
                        Step.Review -> {
                            Title("Seu dia ficou assim", if (guessed.isEmpty()) "Falta alguma coisa? Dá para mudar tudo depois, na aba Rotina."
                                else "Confira o dia ou a hora de ${guessed.take(3).joinToString(", ")}${if (guessed.size > 3) " e mais ${guessed.size - 3}" else ""}: você não disse, então dei um palpite.")
                            Weekdays(setOf(weekday), Modifier.padding(top = 20.dp)) { weekday = it }
                            val plan = dayPlan(routine.filter { weekday in it.weekdays }, settings.wakeMinute, settings.sleepMinute)
                            Section {
                                plan.forEachIndexed { i, slot ->
                                    SlotCell(plan, i) {
                                        if (slot is DaySlot.Block) chosen.find { slot.block in it.blocks }?.let { step = if (it.isMeal) Step.Meals else Step.Topic(it.id) } else naming = true
                                    }
                                }
                            }
                            TextButton({ naming = true }, Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp)) { Text("Adicionar outra atividade") }
                        }
                        Step.Permission -> {
                            Title("Avisos na hora certa", "O ${host.device} vai pedir permissão para notificações. Sem ela, os lembretes não tocam.")
                            Section {
                                Promise(0, Icons.BellFill, "Marcar, adiar ou iniciar o timer direto na notificação")
                                Promise(1, Icons.Timer, "Timer e próximo bloco sempre à vista")
                                Promise(2, Icons.Lock, "Dados guardados só neste ${host.device}")
                            }
                        }
                    }
                }
            }
        }
        if (step is Step.Topic || step == Step.Meals) TextButton({ step = Step.Review }) { Text("Usar os palpites e revisar") }
        Row(Modifier.widthIn(max = 560.dp).padding(16.dp, 12.dp), Arrangement.spacedBy(12.dp)) {
            if (index > 0 || step == Step.Tell && !router.telling) RoundButton(Icons.Back, "Voltar", onClick = ::back)
            else if (review) RoundButton(Icons.Close, "Fechar", onClick = ::close)
            if (step == Step.Tell) { TellActions(router.story, spoken, { router.story = it }, ::told); return@Row }
            val ok = when (val s = step) { is Step.Topic -> topics.find { it.id == s.id }?.blocks?.all { it.weekdays.isNotEmpty() } == true; else -> chosen.isNotEmpty() }
            MainButton(if (!last) "Continuar" else if (review) "Salvar rotina" else "Começar", Modifier.weight(1f), enabled = ok, onClick = ::next)
        }
    }

    /** Nome, ícone ou cor novos valem em tudo que usa a atividade. O nome só muda onde era o dela. */
    fun restyle(old: Category, new: Category) {
        topics = topics.map { t ->
            if (t.blocks.none { it.category.id == old.id }) t
            else t.copy(blocks = t.blocks.map { if (it.category.id == old.id) it.copy(category = new, title = if (it.title == old.label) new.label else it.title) else it }, touched = true)
        }
    }

    if (naming) ActivityEditor(Category(label = ""), onDismiss = { naming = false }, onSave = ::addOwn)
    editing?.let { t -> ActivityEditor(t.first.category, onDismiss = { editing = null }) { a -> restyle(t.first.category, a) } }
}

@Composable
private fun Tile(category: Category?, text: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) = Row(
    modifier.fillMaxHeight().heightIn(min = 60.dp).clip(RoundedCornerShape(20.dp)).background(if (on) colors.secondaryContainer else accents.card)
        .then(if (category == null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier.toggleable(on, role = Role.Checkbox) { onClick() })
        .padding(horizontal = 10.dp, vertical = 8.dp),
    Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
) {
    if (category == null) Box(Modifier.size(40.dp), Alignment.Center) { Icon(Icons.Add, null, tint = colors.primary) } else CategoryIcon(category)
    Text(text, Modifier.weight(1f), style = type.titleSmall, color = if (on) colors.onSecondaryContainer else colors.onSurface)
    if (on) Icon(Icons.CheckCircle, null, Modifier.size(20.dp), tint = colors.primary)
}

@Composable
fun Title(title: String, text: String) = Column(Modifier.padding(horizontal = 4.dp), Arrangement.spacedBy(6.dp)) {
    Text(title, style = type.headlineLarge)
    Text(text, style = type.bodyLarge, color = colors.onSurfaceVariant)
}

@Composable
private fun Promise(index: Int, icon: ImageVector, text: String) = Cell(index, 3) {
    Icon(icon, null, tint = colors.primary)
    Text(text, style = type.bodyLarge)
}
