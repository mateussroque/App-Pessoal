package app.pessoal.rotina.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import app.pessoal.rotina.core.BlockStatus
import app.pessoal.rotina.core.DayKey
import app.pessoal.rotina.core.GOOD_DAY
import app.pessoal.rotina.core.addForgottenWater
import app.pessoal.rotina.core.durationText
import app.pessoal.rotina.core.hhmm
import app.pessoal.rotina.core.litros
import app.pessoal.rotina.core.log
import app.pessoal.rotina.core.pastBlocks
import app.pessoal.rotina.core.removeWater
import app.pessoal.rotina.core.score
import app.pessoal.rotina.core.setNote
import app.pessoal.rotina.core.setStatus
import java.time.LocalDate

/** Um dia que já passou: o que aconteceu, e corrigir o que ficou sem marcar. */
@Composable
fun PastSheet(day: DayKey) {
    val store = LocalStore.current
    val data = store.data
    val log = data.log(day)
    val blocks = data.pastBlocks(day)
    val score = data.score(day)
    val good = (score ?: 0.0) >= GOOD_DAY
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
        SheetTitle(LocalDate.parse(day).text("EEEE, d 'de' MMM").replaceFirstChar { it.uppercaseChar() })
        Text(score?.let { "${(it * 100).toInt()}% do dia" + if (good) ", um dia bom" else "" } ?: if (log.off) "Folga" else "Sem registro",
            Modifier.padding(start = 4.dp), style = type.bodyLarge, color = if (good) accents.good else colors.onSurfaceVariant)
        val focus = log.sessions.sumOf { it.minutes }
        Section(footer = "Esqueceu de marcar? Toque no círculo. O dia e a sequência são refeitos.") {
            val count = blocks.size + if (focus > 0) 2 else 1
            blocks.forEachIndexed { i, b ->
                val status = log.status[b.id]
                fun toggle() = store.apply { _, _ -> setStatus(b.id, if (status == BlockStatus.DONE) null else BlockStatus.DONE, day) }
                Cell(i, count, onClick = ::toggle, clickLabel = if (status == BlockStatus.DONE) "Desmarcar" else "Marcar") {
                    Handed(target = { Check(b.title, status != null, if (status == BlockStatus.SKIPPED) colors.outline else accents.of(b.category), if (status == BlockStatus.SKIPPED) Icons.Skip else Icons.Check, ::toggle) }) {
                        CategoryIcon(b.category)
                        Texts(b.title, listOfNotNull(if (b.durationMinutes == 0) "Saiu da rotina depois" else hhmm(b.startMinute), status?.label?.takeIf { status != BlockStatus.DONE }).joinToString(" · "))
                    }
                }
            }
            Cell(blocks.size, count) {
                Icon(Icons.Drop, null, Modifier.padding(8.dp), tint = accents.water)
                Texts("Água", "${litros(log.waterMl)} de ${litros(log.waterGoalMl)}")
                if (log.water.isNotEmpty()) SideButton("−", Modifier.semantics { contentDescription = "Tirar um copo" }) { store.apply { _, _ -> removeWater(day) } }
                SideButton("+${data.settings.cupMl}", Modifier.semantics { contentDescription = "Somar um copo" }) { store.apply { _, clock -> addForgottenWater(settings.cupMl, day, clock) } }
            }
            if (focus > 0) Cell(count - 1, count) {
                Icon(Icons.Timer, null, Modifier.padding(8.dp), tint = colors.primary)
                Texts("Foco", durationText(focus))
            }
        }
        Section("Nota") { NoteCell(day, "Escrever sobre este dia") }
    }
}

/** Como foi o dia, nas palavras da pessoa. Tocar abre para escrever. */
@Composable
fun NoteCell(day: DayKey, hint: String) {
    val note = LocalStore.current.data.log(day).note
    var writing by remember { mutableStateOf(false) }
    Cell(onClick = { writing = true }, clickLabel = if (note.isEmpty()) "Escrever" else "Editar") {
        Icon(Icons.Edit, null, Modifier.padding(8.dp), tint = colors.primary)
        Text(note.ifEmpty { hint }, Modifier.weight(1f), style = type.bodyLarge)
    }
    if (writing) NoteDialog(day, note) { writing = false }
}

/** Salva ao fechar, de qualquer jeito: pelo botão ou tocando fora. */
@Composable
private fun NoteDialog(day: DayKey, note: String, onClose: () -> Unit) {
    val store = LocalStore.current
    val focus = remember { FocusRequester() }
    var text by remember { mutableStateOf(TextFieldValue(note, TextRange(note.length))) }
    val original = remember { note }
    // Sem mudança, não grava: outro aparelho pode ter escrito nesse meio-tempo.
    fun save() { if (text.text != original) store.apply { _, _ -> setNote(text.text, day) }; onClose() }
    val router = LocalRouter.current
    DisposableEffect(text.text != original) { router.editing = text.text != original; onDispose { router.editing = false } }
    Panel("Como foi o dia?", ::save, { Button(::save, Modifier.heightIn(min = 48.dp)) { Text("Pronto") } }) {
        LaunchedEffect(Unit) { focus.requestFocus() }
        OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().padding(vertical = 16.dp).focusRequester(focus), placeholder = { Text("O que deu certo, o que atrapalhou") },
            minLines = 3, maxLines = 8, shape = RoundedCornerShape(24.dp), keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences))
    }
}
