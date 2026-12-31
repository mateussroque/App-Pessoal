package app.pessoal.rotina.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.pessoal.rotina.core.Spoken
import app.pessoal.rotina.core.hhmm
import app.pessoal.rotina.core.litros
import app.pessoal.rotina.core.weekdaysText
import kotlinx.coroutines.launch

private const val EXAMPLE = "Acordo às 7, trabalho das 9 às 18 de segunda a sexta, almoço ao meio-dia, treino segunda, quarta e sexta às 19h e durmo às 23h."

/** A pessoa conta o dia e vê, na hora, o que deu para entender. */
@Composable
fun Tell(text: String, spoken: Spoken, onText: (String) -> Unit) {
    val host = LocalHost.current
    val voice = host.voice
    Title("Conte o seu dia", "Do seu jeito, falando ou escrevendo. Nada é salvo antes de você conferir.")
    OutlinedTextField(text, onText, Modifier.fillMaxWidth().padding(top = 16.dp), placeholder = { Text(EXAMPLE) }, minLines = 5, maxLines = 10,
        readOnly = voice?.listening == true, shape = segment(0, 1), textStyle = type.bodyLarge, keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences))
    val note = voice?.problem ?: if (voice?.listening == true) "Ouvindo. Toque em Parar quando terminar." else host.voiceTip.takeIf { text.isEmpty() }
    if (note != null) Text(note, Modifier.padding(16.dp, 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = type.bodyMedium,
        color = if (voice?.problem != null) colors.error else colors.onSurfaceVariant)
    if (spoken.isEmpty && spoken.missed.isEmpty()) return

    val day = listOfNotNull(spoken.wake?.let { "Acordo às ${hhmm(it)}" }, spoken.sleep?.let { "Durmo às ${hhmm(it)}" },
        spoken.waterMl?.let { "Água: ${litros(it)}" }, spoken.cupMl?.let { "Copo de ${litros(it)}" })
    val rows = spoken.blocks.size + if (day.isEmpty()) 0 else 1
    val missed = spoken.missed.takeIf { it.isNotEmpty() }?.joinToString(", ") { "\u201c$it\u201d" }
    Section(if (rows > 0) "O que entendi" else null, missed?.let { "Não encaixei: $it. Diga também a hora, como \u201cviolão às 20h\u201d." }) {
        if (day.isNotEmpty()) Cell(0, rows) { Text(day.joinToString(" · "), style = type.bodyLarge) }
        spoken.blocks.forEachIndexed { i, b ->
            Cell(i + rows - spoken.blocks.size, rows) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    CategoryIcon(b.category)
                    Texts(b.title, weekdaysText(b.weekdays) + if (b.title in spoken.guessed) " · palpite" else "")
                    Column(horizontalAlignment = Alignment.End) {
                        Text(hhmm(b.startMinute), style = type.titleMedium)
                        Text("até ${hhmm(b.endMinute)}", style = type.bodySmall, color = colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/** Uma ação principal por vez: falar, parar, conferir. */
@Composable
fun RowScope.TellActions(text: String, spoken: Spoken, onText: (String) -> Unit, onDone: () -> Unit) {
    val voice = LocalHost.current.voice
    val scope = rememberCoroutineScope()
    val talk: () -> Unit = { scope.launch { voice?.start(text, onText) } }
    when {
        voice?.listening == true -> MainButton("Parar", Modifier.weight(1f), Icons.Stop, onClick = voice::stop)
        voice != null && text.isBlank() -> MainButton("Falar", Modifier.weight(1f), Icons.Mic, onClick = talk)
        else -> {
            if (voice != null) RoundButton(Icons.Mic, "Continuar falando", onClick = talk)
            MainButton("Conferir", Modifier.weight(1f), enabled = !spoken.isEmpty, onClick = onDone)
        }
    }
}
