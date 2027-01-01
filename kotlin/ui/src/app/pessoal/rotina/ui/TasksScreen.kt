@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package app.pessoal.rotina.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pessoal.rotina.core.Category
import app.pessoal.rotina.core.DayClock
import app.pessoal.rotina.core.DayKey
import app.pessoal.rotina.core.RoutineBlock
import app.pessoal.rotina.core.bringForward
import app.pessoal.rotina.core.movable
import app.pessoal.rotina.core.restore
import app.pessoal.rotina.core.saveTask
import app.pessoal.rotina.core.TaskItem
import app.pessoal.rotina.core.WorkTask
import app.pessoal.rotina.core.itemsText
import app.pessoal.rotina.core.setItem
import app.pessoal.rotina.core.tidy
import app.pessoal.rotina.core.hearTask
import app.pessoal.rotina.core.freeMinute
import app.pessoal.rotina.core.hhmm
import app.pessoal.rotina.core.dated
import app.pessoal.rotina.core.next
import app.pessoal.rotina.core.repeatOptions
import app.pessoal.rotina.core.repeatText
import app.pessoal.rotina.core.setTask
import app.pessoal.rotina.core.taskOrder
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun TasksScreen(inner: PaddingValues) {
    val store = LocalStore.current
    val router = LocalRouter.current
    val today = store.today
    val open = store.data.tasks.filter { it.doneAt == null }.sortedWith(taskOrder)
    val done = store.data.tasks.filter { it.doneAt != null }.sortedByDescending { it.doneAt }.take(20)
    Page("Tarefas", inner, extraBottom = 96.dp) {
        if (store.data.tasks.isEmpty()) Empty(Icons.Tasks, "Nenhuma tarefa", "Toque em + para anotar a primeira.", Modifier.padding(top = 80.dp))
        listOf(
            "Atrasadas" to open.filter { it.dueDay != null && it.dueDay!! < today },
            "Hoje" to open.filter { it.dueDay == today },
            "Próximas" to open.filter { it.dueDay != null && it.dueDay!! > today },
            "Sem data" to open.filter { it.dueDay == null },
            "Concluídas" to done,
        ).forEach { (title, list) ->
            val late = if (title == "Atrasadas") list.filter { it.movable(today) } else emptyList()
            val count = if (late.isNotEmpty()) list.size + 1 else list.size
            if (list.isNotEmpty()) Section(title) {
                list.forEachIndexed { i, t -> key(t.id) { TaskRow(t, i, count) } }
                if (late.isNotEmpty()) Cell(count - 1, count, onClick = {
                    store.apply { now, clock -> bringForward(clock.key(now)) }
                    router.say(if (late.size == 1) "Passou para hoje." else "${late.size} tarefas passaram para hoje.") {
                        store.apply { _, _ -> restore(late) }
                    }
                }) { Text("Passar para hoje", style = type.titleMedium, color = colors.primary) }
            }
        }
    }
}

/** Botão "+", do lado da mão que a pessoa usa. */
@Composable
fun Fab() {
    val router = LocalRouter.current
    val weekday = LocalWeekday.current
    when (router.tab) {
        Tab.TASKS -> FloatingActionButton({ router.sheet = Sheet.NewTask }, containerColor = colors.primary) { Icon(Icons.Add, "Nova tarefa") }
        Tab.ROUTINE -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val add = @Composable { FloatingActionButton({ router.cover = Cover.EditBlock(newBlock(weekday.value), weekday.value) }, containerColor = colors.primary) { Icon(Icons.Add, "Novo bloco") } }
            val left = LocalStore.current.data.settings.leftHanded
            if (left) add()
            FloatingActionButton({ router.telling = true; router.reviewing = true }) { Icon(Icons.Mic, "Mudar falando") }
            if (!left) add()
        }
        else -> Unit
    }
}

@Composable
fun TaskRow(task: WorkTask, index: Int, count: Int, showsDay: Boolean = true) {
    val store = LocalStore.current
    val router = LocalRouter.current
    val done = task.doneAt != null
    val today = store.today
    val overdue = !done && (task.dueDay ?: "9999") < today
    val time = task.dueMinute?.let(::hhmm)
    val date = when (task.dueDay) {
        null -> null
        today -> time // a seção já diz "Hoje"
        else -> if (!showsDay) time else {
            val name = if (task.dueDay == store.clock.adding(1, today)) "Amanhã" else LocalDate.parse(task.dueDay).text("d 'de' MMM")
            listOfNotNull(name, time).joinToString(", ")
        }
    }
    val detail = listOfNotNull(date, task.repeats?.let(::repeatText), task.itemsText).joinToString(" · ").ifEmpty { null }
    Cell(index, count, onClick = { router.cover = Cover.EditTask(task) }, clickLabel = "Editar") {
        Handed(target = {
            Check(task.title, done, colors.primary) {
                val next = if (done) null else task.next(today, store.clock, store.time())?.dueDay
                store.apply { now, clock -> setTask(task.id, !done, now, clock) }
                if (!done) router.say(if (next == null) "Tarefa concluída." else "Concluída. Volta ${whenText(next, store)}.") { store.apply { now, clock -> setTask(task.id, false, now, clock) } }
            }
        }) {
            if (task.important) Icon(Icons.Important, "Importante", tint = colors.error)
            Column(Modifier.weight(1f)) {
                Row { Texts(task.title, detail, muted = done, detailColor = if (overdue) colors.error else colors.onSurfaceVariant) }
                task.note?.let { Text(it, style = type.bodyMedium, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}

/**
 * Se for hoje, o próximo horário livre da rotina ou, com o dia cheio, a próxima hora cheia; 09:00 nos outros dias.
 * null = o dia está virando, só amanhã.
 */
private fun suggestedMinute(today: Boolean, store: Store): Int? {
    if (!today) return 9 * 60
    val now = store.clock.minute(store.time())
    store.data.freeMinute(30, DayClock.order(now) + 5, store.today, store.clock)?.let { return it }
    val hour = now / 60
    return if ((hour + 1) * 60 == DayClock.CUTOFF_MINUTE) null else (hour + 1) % 24 * 60
}

private fun dayName(day: DayKey, store: Store) = when (day) {
    store.today -> "Hoje"
    store.clock.adding(1, store.today) -> "Amanhã"
    else -> LocalDate.parse(day).text("EEE, d 'de' MMM")
}

private fun whenText(day: DayKey, store: Store) =
    if (day == store.clock.adding(1, store.today)) "amanhã" else "em ${LocalDate.parse(day).text("d 'de' MMM")}"

@Composable
private fun PastWarning(day: DayKey, minute: Int) {
    val store = LocalStore.current
    if (store.clock.date(day, minute) <= Instant.now())
        Text("Esse horário já passou: não vai tocar.", Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = type.bodyMedium, color = colors.error)
}

/** Folha curta com o teclado já aberto. Enter adiciona e deixa pronta para a próxima. */
@Composable
fun ColumnScope.QuickTask() {
    val store = LocalStore.current
    val router = LocalRouter.current
    val haptic = LocalHapticFeedback.current
    val focus = remember { FocusRequester() }
    var due by remember { mutableStateOf("Hoje") }
    var minute by remember { mutableStateOf<Int?>(null) }
    /** A pessoa não quis o dia ou a hora que o texto dizia. */
    var plain by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { focus.requestFocus() }

    val text = router.draft
    val heard = remember(text, plain) { if (plain) null else hearTask(text, store.today, store.clock.minute(store.time())).takeIf { it.day != null || it.important || it.items.isNotEmpty() } }
    val dueDay = when (due) { "Hoje" -> store.today; "Amanhã" -> store.clock.adding(1, store.today); else -> null }
    fun add() {
        if (text.isBlank()) return
        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        val day = heard?.day ?: dueDay
        val task = WorkTask(title = heard?.title ?: text.trim(), important = heard?.important ?: false, repeats = heard?.repeats, createdAt = store.time(),
            items = heard?.items?.map { TaskItem(text = it) }?.ifEmpty { null },
            dueMinute = if (heard?.day != null) heard.minute else minute.takeIf { day != null }, dueDay = day)
        store.apply { _, _ -> copy(tasks = tasks + task) }
        router.draft = ""
        minute = null
        plain = false
    }

    SheetBody(14.dp, { MainButton("Adicionar", Modifier.fillMaxWidth(), enabled = text.isNotBlank()) { add(); router.sheet = null } }) {
        OutlinedTextField(text, { router.draft = it }, Modifier.fillMaxWidth().focusRequester(focus), placeholder = { Text("Dentista sexta às 15h") },
            label = { Text("O que precisa ser feito?") },
            singleLine = true, shape = segment(0, 1), textStyle = type.bodyLarge,
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next), keyboardActions = KeyboardActions { add() })
        if (heard != null) InputChip(true, { plain = true }, {
            Text(listOfNotNull("Importante".takeIf { heard.important }, heard.day?.let { dayName(it, store) }, heard.minute?.let(::hhmm), heard.repeats?.let(::repeatText), "${heard.items.size} itens".takeIf { heard.items.isNotEmpty() }).joinToString(" · "))
        }, trailingIcon = { Icon(Icons.Close, "Não usar", Modifier.size(18.dp)) })
        if (heard?.day != null) heard.minute?.let { PastWarning(heard.day!!, it) }
        else Choice(listOf("Hoje", "Amanhã", "Sem data"), due, { it }) { due = it }
        if (dueDay != null && heard?.day == null) {
            val m = minute
            if (m == null) TextButton({ minute = suggestedMinute(due == "Hoje", store) ?: run { due = "Amanhã"; 9 * 60 } }) { Icon(Icons.Bell, null, Modifier.padding(end = 8.dp)); Text("Lembrar em um horário") }
            else Column { TimeCell("Lembrar às", m) { minute = it }; PastWarning(dueDay, m) }
        }
    }
}

@Composable
fun TaskEditor(opened: WorkTask, onClose: () -> Unit) {
    val store = LocalStore.current
    val router = LocalRouter.current
    var original by remember { mutableStateOf(opened) }
    var task by remember { mutableStateOf(opened) }
    var adding by remember { mutableStateOf("") }
    var dating by remember { mutableStateOf(false) }
    var repeating by remember { mutableStateOf(false) }
    val day = task.dueDay
    val tomorrow = store.clock.adding(1, store.today)
    fun save(t: WorkTask) = store.apply { _, _ -> saveTask(t, original) }
    fun withNewItem() = if (adding.isBlank()) task else task.copy(items = task.items.orEmpty() + TaskItem(text = adding.trim()))
    /** Como está na tela, sem nada em branco. */
    fun written() = withNewItem().copy(title = task.title.ifBlank { original.title }).tidy
    /** Marcar vale na hora, sem Salvar: é o que se faz no meio do mercado. */
    fun tick(item: TaskItem) {
        task = task.setItem(item.id, !item.done)
        original = original.setItem(item.id, !item.done)
        store.apply { _, _ -> setItem(item.id, original.id, !item.done) }
    }
    EditorFrame("Editar tarefa", task != original || adding.isNotBlank(), task.title.isNotBlank(), onClose, { save(written()); onClose() }) {
        Section {
            OutlinedTextField(task.title, { task = task.copy(title = it) }, Modifier.fillMaxWidth(), label = { Text("Tarefa") }, shape = segment(0, 2),
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences))
            OutlinedTextField(task.note.orEmpty(), { v -> task = task.copy(note = v.ifEmpty { null }) }, Modifier.fillMaxWidth(), label = { Text("Anotações") }, maxLines = 6, shape = segment(1, 2),
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences))
        }
        Section("Itens") {
            val items = task.items.orEmpty()
            items.forEachIndexed { i, item ->
                key(item.id) {
                    Cell(i, items.size + 1) {
                        Handed(target = { Check(item.text, item.done, colors.primary) { tick(item) } }) {
                            BasicTextField(item.text, { v -> task = task.copy(items = task.items?.map { if (it.id == item.id) it.copy(text = v) else it }) },
                                Modifier.weight(1f).semantics { contentDescription = "Item" }, singleLine = true, cursorBrush = SolidColor(colors.primary),
                                textStyle = type.bodyLarge.copy(color = if (item.done) colors.onSurfaceVariant else colors.onSurface))
                        }
                    }
                }
            }
            OutlinedTextField(adding, { adding = it }, Modifier.fillMaxWidth(), label = { Text("Adicionar item") }, singleLine = true, shape = segment(items.size, items.size + 1),
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next), keyboardActions = KeyboardActions { task = withNewItem(); adding = "" })
        }
        Section { SwitchCell("Importante", task.important) { task = task.copy(important = it) } }
        Section {
            val rows = if (day == null) 1 else if (task.dueMinute == null) 4 else 5
            SwitchCell("Com data", day != null, 0, rows) { task = task.dated(if (it) store.today else null, store.clock) }
            if (day != null) {
                ValueCell("Data", LocalDate.parse(day).text("EEE, d 'de' MMM"), 1, rows) { dating = true }
                ValueCell("Repetir", task.repeats?.let(::repeatText) ?: "Nunca", 2, rows) { repeating = true }
                SwitchCell("Lembrar em um horário", task.dueMinute != null, 3, rows) {
                    val minute = suggestedMinute(day == store.today, store)
                    task = when {
                        !it -> task.copy(dueMinute = null)
                        minute == null -> task.dated(tomorrow, store.clock).copy(dueMinute = 9 * 60)
                        else -> task.copy(dueMinute = minute)
                    }
                }
                task.dueMinute?.let { m -> TimeCell("Horário", m, 4, rows) { task = task.copy(dueMinute = it) }; PastWarning(day, m) }
            }
        }
        if (original.doneAt == null) Section {
            Cell(onClick = {
                val t = written()
                save(t)
                onClose()
                router.sheet = Sheet.FocusSetup(t)
            }) {
                Icon(Icons.Timer, null, tint = colors.primary)
                Text("Iniciar timer", style = type.bodyLarge)
            }
        }
        Section {
            val movable = original.doneAt == null && day != tomorrow
            if (movable) Cell(0, 2, onClick = {
                save(written().copy(dueDay = tomorrow))
                onClose()
                router.say("Passou para amanhã.") { store.apply { _, _ -> restore(listOf(original)) } } // só o dia volta; o que foi escrito fica
            }) {
                Icon(Icons.Skip, null, tint = colors.primary)
                Text("Passar para amanhã", style = type.bodyLarge)
            }
            Cell(if (movable) 1 else 0, if (movable) 2 else 1, onClick = {
                store.apply { _, _ -> copy(tasks = tasks.filter { it.id != original.id }) }
                onClose()
                router.say("Tarefa apagada.") { store.apply { _, _ -> restore(listOf(original)) } }
            }) {
                Icon(Icons.Delete, null, tint = colors.error)
                Text("Apagar tarefa", style = type.bodyLarge, color = colors.error)
            }
        }
    }
    if (repeating) OptionsDialog("Repetir", "Ao concluir, a próxima aparece no dia certo.",
        listOf("Nunca" to { task = task.copy(repeats = null) }) + task.repeatOptions(store.clock).map { r -> repeatText(r) to { task = task.copy(repeats = r) } }) { repeating = false }
    if (dating && day != null) DayPicker(day, { dating = false }) { task = task.dated(it, store.clock) }
}

/** Calendário. Com [from], os dias antes dele não podem ser escolhidos. */
@Composable
fun DayPicker(day: DayKey, onClose: () -> Unit, from: DayKey? = null, onPick: (DayKey) -> Unit) {
    fun millis(day: DayKey) = LocalDate.parse(day).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val state = rememberDatePickerState(millis(day), selectableDates = object : SelectableDates {
        override fun isSelectableDate(utcTimeMillis: Long) = from == null || utcTimeMillis >= millis(from)
    })
    DatePickerDialog(onClose, {
        TextButton({
            state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()) }
            onClose()
        }) { Text("Usar") }
    }, dismissButton = { TextButton(onClose) { Text("Cancelar") } }) { DatePicker(state) }
}
