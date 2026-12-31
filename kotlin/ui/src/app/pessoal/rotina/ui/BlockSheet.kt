package app.pessoal.rotina.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.pessoal.rotina.core.BlockStatus
import app.pessoal.rotina.core.Category
import app.pessoal.rotina.core.DayKey
import app.pessoal.rotina.core.blocksOn
import app.pessoal.rotina.core.hhmm
import app.pessoal.rotina.core.move
import app.pessoal.rotina.core.postponed
import app.pessoal.rotina.core.pushed
import app.pessoal.rotina.core.Shift
import app.pessoal.rotina.core.text
import app.pessoal.rotina.core.setStatus
import app.pessoal.rotina.core.status
import java.util.UUID

/** Tudo o que dá para fazer com um bloco num dia: começar, adiar, pular. As ações ficam na altura do polegar. */
@Composable
fun ColumnScope.BlockSheet(id: UUID, day: DayKey) {
    val store = LocalStore.current
    val router = LocalRouter.current
    val isToday = day == store.today
    // Ao fechar, guarda o que estava na tela: a folha desce sem trocar de conteúdo.
    val live = router.sheet == Sheet.Block(id, day)
    var data by remember { mutableStateOf(store.data) }
    if (live) data = store.data
    val b = data.blocksOn(day, store.clock).firstOrNull { it.id == id } ?: return
    val original = data.blocks.first { it.id == id }
    val status = data.status(id, day)
    var picking by remember { mutableStateOf(false) }

    fun close() { router.sheet = null }
    fun set(s: BlockStatus?) { if (s == BlockStatus.DONE) store.complete(id) else store.apply { _, _ -> setStatus(id, s, day) }; close() }
    fun move(m: Int?, others: List<Shift> = emptyList()) { store.apply { _, _ -> move(id, m, day).move(others, day) }; close() }
    /** Se o novo horário encosta no que vem depois, pergunta se o resto vai junto. */
    var crowding by remember { mutableStateOf<Pair<Int, List<Shift>>?>(null) }
    fun choose(m: Int) {
        val others = store.data.pushed(id, m, day, store.clock)
        if (others.isEmpty()) move(m) else crowding = m to others
    }
    fun postpone(m: Int) { store.data.postponed(id, m, day, store.time(), store.clock)?.let(::choose) }

    SheetBody(12.dp, {
        val wide = Modifier.fillMaxWidth()
        when {
            status != null -> MainButton("Desmarcar", wide, Icons.Undo) { set(null) }
            !isToday -> MainButton("Pronto", wide) { close() }
            b.category.hasTimer -> MainButton("Iniciar timer", wide, Icons.Play) { store.start(b); router.focus(true) }
            else -> MainButton("Feito", wide, Icons.Check) { set(BlockStatus.DONE) }
        }
    }) {
        Row(Modifier.padding(bottom = 4.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            CategoryIcon(b.category, 52.dp)
            Column(Modifier.weight(1f)) {
                Text(b.title, style = type.headlineSmall)
                Text(status?.label ?: ((if (isToday) "" else "Amanhã, ") + "${hhmm(b.startMinute)} – ${hhmm((b.startMinute + b.durationMinutes) % 1440)}"),
                    style = type.bodyLarge, color = colors.onSurfaceVariant)
            }
        }
        if (status == null) {
            Text(if (isToday) "Mais tarde, só hoje" else "Outro horário, só amanhã", style = type.titleSmall, color = colors.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OptionButton("+30 min", Modifier.weight(1f)) { postpone(30) }
                OptionButton("+1 h", Modifier.weight(1f)) { postpone(60) }
                OptionButton("Horário", Modifier.weight(1f)) { picking = true }
            }
            if (original.startMinute != b.startMinute) OptionButton("Voltar para ${hhmm(original.startMinute)}", Modifier.fillMaxWidth()) { move(null) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (b.category == Category.REFEICAO && isToday) OptionButton("Fora do plano", Modifier.weight(1f)) { set(BlockStatus.OFF_PLAN) }
                OptionButton(if (isToday) "Pular hoje" else "Pular amanhã", Modifier.weight(1f)) { set(BlockStatus.SKIPPED) }
                if (b.category.hasTimer && isToday) OptionButton("Já fiz", Modifier.weight(1f)) { set(BlockStatus.DONE) }
            }
        }
        TextButton({ close(); router.cover = Cover.EditBlock(original, store.clock.weekday(day)) }, Modifier.align(Alignment.CenterHorizontally)) {
            Icon(Icons.Edit, null, Modifier.padding(end = 8.dp))
            Text("Editar na rotina", style = type.labelLarge)
        }
    }
    if (picking) TimeDialog("Novo horário", b.startMinute, { picking = false }) { picking = false; choose(it) }
    crowding?.let { (m, others) -> PushDialog(b.title, m, others, { move(m, it) }) { crowding = null } }
}

/** O que vem depois anda junto ou fica onde está. */
@Composable
private fun PushDialog(title: String, minute: Int, others: List<Shift>, onMove: (List<Shift>) -> Unit, onDismiss: () -> Unit) = OptionsDialog(
    if (others.size == 1) "${others[0].block.title} vem logo depois" else "${others.size} blocos vêm logo depois",
    "Com $title às ${hhmm(minute)}, dá para empurrar o que vem depois, só neste dia:\n\n${others.text}",
    listOf("Empurrar também" to { onMove(others) }, "Mudar só este" to { onMove(emptyList()) }), onDismiss = onDismiss,
)
