@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package app.pessoal.rotina.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.pessoal.rotina.core.Category
import app.pessoal.rotina.core.DayClock
import app.pessoal.rotina.core.DayKey
import app.pessoal.rotina.core.RoutineBlock
import app.pessoal.rotina.core.WorkTask
import app.pessoal.rotina.core.hhmm
import app.pessoal.rotina.core.setTask
import app.pessoal.rotina.core.taskOrder
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun TasksScreen(inner: PaddingValues) {
    val store = LocalStore.current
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
            if (list.isNotEmpty()) Section(title) { list.forEachIndexed { i, t -> key(t.id) { TaskRow(t, i, list.size) } } }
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
        Tab.ROUTINE -> FloatingActionButton({
            router.cover = Cover.EditBlock(RoutineBlock(title = "", category = Category.ESTUDO, weekdays = setOf(weekday.value),
                startMinute = 480, durationMinutes = 50, reminderLead = 5, createdAt = Instant.now()), weekday.value)
        }, containerColor = colors.primary) { Icon(Icons.Add, "Novo bloco") }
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
    val detail = when (task.dueDay) {
        null -> null
        today -> time // a seção já diz "Hoje"
        else -> if (!showsDay) time else {
            val name = if (task.dueDay == store.clock.adding(1, today)) "Amanhã" else LocalDate.parse(task.dueDay).text("d 'de' MMM")
            listOfNotNull(name, time).joinToString(", ")
        }
    }
    Cell(index, count, onClick = { router.cover = Cover.EditTask(task) }, clickLabel = "Editar") {
        Handed(target = {
            Check(task.title, done, colors.primary) {
                store.apply { now, _ -> setTask(task.id, !done, now) }
                if (!done) router.say("Tarefa concluída.") { store.apply { now, _ -> setTask(task.id, false, now) } }
            }
        }) {
            if (task.important) Icon(Icons.Important, "Importante", tint = colors.error)
            Texts(task.title, detail, muted = done, detailColor = if (overdue) colors.error else colors.onSurfaceVariant)
        }
    }
}

/** Próxima hora cheia se for hoje; 09:00 nos outros dias. null = o dia está virando, só amanhã. */
private fun suggestedMinute(today: Boolean, store: Store): Int? {
    if (!today) return 9 * 60
    val hour = store.clock.minute(Instant.now()) / 60
    return if ((hour + 1) * 60 == DayClock.CUTOFF_MINUTE) null else (hour + 1) % 24 * 60
}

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
    LaunchedEffect(Unit) { focus.requestFocus() }

    val text = router.draft
    val dueDay = when (due) { "Hoje" -> store.today; "Amanhã" -> store.clock.adding(1, store.today); else -> null }
    fun add() {
        if (text.isBlank()) return
        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        val task = WorkTask(title = text.trim(), createdAt = store.time(), dueMinute = minute.takeIf { dueDay != null }, dueDay = dueDay)
        store.apply { _, _ -> copy(tasks = tasks + task) }
        router.draft = ""
        minute = null
    }

    SheetBody(14.dp, { MainButton("Adicionar", Modifier.fillMaxWidth(), enabled = text.isNotBlank()) { add(); router.sheet = null } }) {
        OutlinedTextField(text, { router.draft = it }, Modifier.fillMaxWidth().focusRequester(focus), placeholder = { Text("O que precisa ser feito?") },
            singleLine = true, shape = segment(0, 1), textStyle = type.bodyLarge,
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next), keyboardActions = KeyboardActions { add() })
        Choice(listOf("Hoje", "Amanhã", "Sem data"), due, { it }) { due = it }
        if (dueDay != null) {
            val m = minute
            if (m == null) TextButton({ minute = suggestedMinute(due == "Hoje", store) ?: run { due = "Amanhã"; 9 * 60 } }) { Icon(Icons.Bell, null, Modifier.padding(end = 8.dp)); Text("Lembrar em um horário") }
            else Column { TimeCell("Lembrar às", m) { minute = it }; PastWarning(dueDay, m) }
        }
    }
}

@Composable
fun TaskEditor(original: WorkTask, onClose: () -> Unit) {
    val store = LocalStore.current
    val router = LocalRouter.current
    var task by remember { mutableStateOf(original) }
    var dating by remember { mutableStateOf(false) }
    val day = task.dueDay
    val tomorrow = store.clock.adding(1, store.today)
    fun save(t: WorkTask) = store.apply { _, _ -> copy(tasks = tasks.map { if (it.id == t.id) t else it }) }
    EditorFrame("Editar tarefa", task != original, task.title.isNotBlank(), onClose, { save(task.copy(title = task.title.trim())); onClose() }) {
        Section {
            OutlinedTextField(task.title, { task = task.copy(title = it) }, Modifier.fillMaxWidth(), label = { Text("Tarefa") }, shape = segment(0, 1),
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences))
        }
        Section { SwitchCell("Importante", task.important) { task = task.copy(important = it) } }
        Section {
            val rows = if (day == null) 1 else if (task.dueMinute == null) 3 else 4
            SwitchCell("Com data", day != null, 0, rows) { task = if (it) task.copy(dueDay = store.today) else task.copy(dueDay = null, dueMinute = null) }
            if (day != null) {
                ValueCell("Data", LocalDate.parse(day).text("EEE, d 'de' MMM"), 1, rows) { dating = true }
                SwitchCell("Lembrar em um horário", task.dueMinute != null, 2, rows) {
                    val minute = suggestedMinute(day == store.today, store)
                    task = when {
                        !it -> task.copy(dueMinute = null)
                        minute == null -> task.copy(dueDay = tomorrow, dueMinute = 9 * 60)
                        else -> task.copy(dueMinute = minute)
                    }
                }
                task.dueMinute?.let { m -> TimeCell("Horário", m, 3, rows) { task = task.copy(dueMinute = it) }; PastWarning(day, m) }
            }
        }
        Section {
            val movable = original.doneAt == null && day != tomorrow
            if (movable) Cell(0, 2, onClick = {
                save(task.copy(title = task.title.trim().ifEmpty { original.title }, dueDay = tomorrow))
                onClose()
                router.say("Passou para amanhã.") { save(original) }
            }) {
                Icon(Icons.Skip, null, tint = colors.primary)
                Text("Passar para amanhã", style = type.bodyLarge)
            }
            Cell(if (movable) 1 else 0, if (movable) 2 else 1, onClick = {
                store.apply { _, _ -> copy(tasks = tasks.filter { it.id != original.id }) }
                onClose()
                router.say("Tarefa apagada.") { store.apply { _, _ -> copy(tasks = tasks + original) } }
            }) {
                Icon(Icons.Delete, null, tint = colors.error)
                Text("Apagar tarefa", style = type.bodyLarge, color = colors.error)
            }
        }
    }
    if (dating && day != null) {
        val state = rememberDatePickerState(LocalDate.parse(day).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog({ dating = false }, {
            TextButton({
                state.selectedDateMillis?.let { task = task.copy(dueDay = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()) }
                dating = false
            }) { Text("Usar") }
        }, dismissButton = { TextButton({ dating = false }) { Text("Cancelar") } }) { DatePicker(state) }
    }
}
