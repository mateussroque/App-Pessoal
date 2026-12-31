package app.pessoal.rotina.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.pessoal.rotina.core.Category
import app.pessoal.rotina.core.DayClock
import app.pessoal.rotina.core.DaySlot
import app.pessoal.rotina.core.RoutineBlock
import app.pessoal.rotina.core.dayPlan
import app.pessoal.rotina.core.deleteBlock
import app.pessoal.rotina.core.durationText
import app.pessoal.rotina.core.hhmm
import app.pessoal.rotina.core.saveBlock
import java.time.Instant

val weekOrder = listOf(2, 3, 4, 5, 6, 7, 1)
fun shortWeekday(wd: Int) = listOf("Dom", "Seg", "Ter", "Qua", "Qui", "Sex", "Sáb")[wd - 1]
private fun onlyOn(wd: Int) =
    listOf("Só aos domingos", "Só às segundas", "Só às terças", "Só às quartas", "Só às quintas", "Só às sextas", "Só aos sábados")[wd - 1]

/** Dia aberto na aba Rotina. Fica fora da tela porque o "+" também usa. */
private val shownWeekday = mutableIntStateOf(DayClock().run { weekday(key(java.time.Instant.now())) })
val LocalWeekday = compositionLocalOf<MutableIntState> { shownWeekday }

@Composable
fun RoutineScreen(inner: PaddingValues) {
    val store = LocalStore.current
    val router = LocalRouter.current
    var weekday by LocalWeekday.current
    val list = store.data.blocks.filter { weekday in it.weekdays }
    val plan = dayPlan(list, store.data.settings.wakeMinute, store.data.settings.sleepMinute)
    Page("Rotina", inner, extraBottom = 88.dp) {
        if (list.isEmpty()) Empty(Icons.Routine, "Dia livre", "Toque em + para adicionar um bloco.", Modifier.padding(top = 80.dp))
        else Section(footer = "Repete toda semana. Ao editar, você escolhe se muda só este dia. Para adiar uma vez, toque no bloco em Hoje.") {
            plan.forEachIndexed { i, slot ->
                SlotCell(plan, i) {
                    router.cover = Cover.EditBlock(when (slot) {
                        is DaySlot.Block -> slot.block
                        is DaySlot.Free -> newBlock(weekday, slot.start, minOf(50, slot.minutes))
                    }, weekday)
                }
            }
        }
    }
}

fun newBlock(weekday: Int, start: Int = 480, minutes: Int = 50) = RoutineBlock(title = "", category = Category.ESTUDO, weekdays = setOf(weekday),
    startMinute = start, durationMinutes = minutes, reminderLead = 5, createdAt = Instant.now())

/** Uma linha do dia: o bloco, ou o espaço livre entre dois. O que acontece dentro de outra coisa entra um pouco. */
@Composable
fun SlotCell(plan: List<DaySlot>, index: Int, onClick: () -> Unit) = when (val slot = plan[index]) {
    is DaySlot.Block -> {
        val b = slot.block
        // Blocos vizinhos formam um grupo; um espaço livre separa.
        val before = plan.take(index).takeLastWhile { it is DaySlot.Block }.size
        val after = plan.drop(index + 1).takeWhile { it is DaySlot.Block }.size
        Cell(before, before + 1 + after, Modifier.padding(start = if (slot.during == null) 0.dp else 28.dp), onClick, "Editar") {
            Row(Modifier.alpha(if (b.isActive) 1f else .5f), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                CategoryIcon(b.category)
                Texts(b.title, if (b.isActive) durationText(b.durationMinutes) + (slot.during?.let { " · junto com $it" } ?: "") else "Desativado")
                Text(hhmm(b.startMinute), style = type.titleMedium, color = colors.onSurfaceVariant)
            }
        }
    }
    is DaySlot.Free -> Row(
        Modifier.fillMaxWidth().clip(CircleShape).clickable(onClickLabel = "Adicionar bloco", role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 16.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Box(Modifier.width(40.dp), Alignment.Center) { Icon(Icons.Add, null, Modifier.size(18.dp), tint = colors.onSurfaceVariant) }
        Text("Livre por ${durationText(slot.minutes)}", Modifier.weight(1f), style = type.bodyMedium, color = colors.onSurfaceVariant)
        Text(hhmm(slot.start), style = type.bodyMedium, color = colors.onSurfaceVariant)
    }
}

/** Dias da semana: escolha um (aba Rotina) ou vários (editor). */
@Composable
fun Weekdays(selected: Set<Int>, modifier: Modifier = Modifier, onToggle: (Int) -> Unit) {
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
        weekOrder.forEach { wd ->
            val on = wd in selected
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp).clip(if (on) CircleShape else RoundedCornerShape(14.dp))
                    .background(if (on) colors.primary else colors.surfaceContainerHighest)
                    .toggleable(on, role = Role.Checkbox) { onToggle(wd) }.semantics { contentDescription = shortWeekday(wd) },
                Alignment.Center,
            ) { FitText(shortWeekday(wd), type.labelMedium, color = if (on) colors.onPrimary else colors.onSurface) }
        }
    }
}

@Composable
fun BlockEditor(original: RoutineBlock, weekday: Int, onClose: () -> Unit) {
    val store = LocalStore.current
    val exists = store.data.blocks.any { it.id == original.id }
    var block by remember { mutableStateOf(original) }
    var steps by remember { mutableStateOf(original.steps.joinToString("\n")) }
    var deleting by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    val edited = block.copy(title = block.title.trim(), steps = steps.lines().map { it.trim() }.filter { it.isNotEmpty() })
    // Só pergunta "este dia ou todos" quando o bloco repete e os dias não foram mexidos.
    val repeats = original.weekdays.size > 1 && weekday in original.weekdays
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (!exists) focus.requestFocus() }

    fun save(only: Int?) { store.apply { now, clock -> saveBlock(edited, only, now, clock) }; onClose() }
    fun delete(only: Int?) { store.apply { _, _ -> deleteBlock(original.id, only) }; onClose() }

    EditorFrame(if (exists) "Editar bloco" else "Novo bloco", edited != original, edited.title.isNotEmpty() && block.weekdays.isNotEmpty(), onClose, {
        if (exists && repeats && edited != original && block.weekdays == original.weekdays) asking = true else save(null)
    }) {
        Section {
            OutlinedTextField(block.title, { block = block.copy(title = it) }, Modifier.fillMaxWidth().focusRequester(focus), label = { Text("Nome") },
                singleLine = true, shape = RoundedCornerShape(24.dp), keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences))
        }
        Section { ActivityCell(block.category) {
            // Escolheu a atividade antes de escrever: o nome dela já serve.
            block = block.copy(category = it, title = if (block.title.isEmpty() || block.title == block.category.label) it.label else block.title)
        } }
        Section("Dias") {
            Weekdays(block.weekdays) { block = block.copy(weekdays = if (it in block.weekdays) block.weekdays - it else block.weekdays + it) }
        }
        Section("Horário") {
            TimeCell("Início", block.startMinute, 0, 4) { block = block.copy(startMinute = it) }
            TimeCell("Fim", block.endMinute, 1, 4) { block = block.endingAt(it) }
            StepperCell({ "Dura ${durationText(it)}" }, block.durationMinutes, 5..1435, 5, 2, 4) { block = block.copy(durationMinutes = it) }
            PickCell("Lembrete", listOf(null, 0, 5, 10, 15, 30, 60), block.reminderLead, {
                when (it) { null -> "Nenhum"; 0 -> "Na hora"; else -> "$it min antes" }
            }, 3, 4) { block = block.copy(reminderLead = it) }
        }
        if (block.category.hasTimer) Section(if (block.category == Category.TREINO) "Exercícios" else "Passos", "Um por linha. Aparecem para marcar durante o timer. Com o tempo no texto, como “Alongar 5 min”, o passo avisa quando acaba e passa ao próximo.") {
            OutlinedTextField(steps, { steps = it }, Modifier.fillMaxWidth(), minLines = 3, maxLines = 10, shape = RoundedCornerShape(24.dp),
                placeholder = { Text(if (block.category == Category.TREINO) "Aquecer 5 min\nSupino 4x10" else "Um item por linha") })
        }
        if (exists) Section {
            SwitchCell("Bloco ativo", block.isActive, 0, 2) { block = block.copy(isActive = it) }
            Cell(1, 2, onClick = { deleting = true }) {
                Icon(Icons.Delete, null, tint = colors.error)
                Text("Apagar bloco", style = type.bodyLarge, color = colors.error)
            }
        }
    }
    if (asking) OptionsDialog("Aplicar a mudança", null, listOf(onlyOn(weekday) to { save(weekday) }, "Todos os dias deste bloco" to { save(null) })) { asking = false }
    if (deleting) OptionsDialog("Apagar este bloco?", null, buildList {
        if (repeats) add(onlyOn(weekday) to { delete(weekday) })
        add((if (repeats) "Todos os dias" else "Apagar") to { delete(null) })
    }, destructive = true) { deleting = false }
}
