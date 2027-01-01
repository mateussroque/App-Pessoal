package app.pessoal.rotina.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pessoal.rotina.core.DayKey
import app.pessoal.rotina.core.GOOD_DAY
import app.pessoal.rotina.core.RHYTHM_DAYS
import app.pessoal.rotina.core.durationText
import app.pessoal.rotina.core.focusMinutes
import app.pessoal.rotina.core.hhmm
import app.pessoal.rotina.core.kgText
import app.pessoal.rotina.core.loadProgress
import app.pessoal.rotina.core.log
import app.pessoal.rotina.core.notes
import app.pessoal.rotina.core.rhythm
import app.pessoal.rotina.core.saveBlock
import app.pessoal.rotina.core.score
import java.time.LocalDate

/** Um quadrinho do histórico: com registro, abre o dia. */
@Composable
fun Modifier.pastDay(day: DayKey, open: Boolean, spoken: String): Modifier {
    val router = LocalRouter.current
    val show = { router.sheet = Sheet.Past(day) }
    return if (!open) clearAndSetSemantics { contentDescription = spoken }
    else clickable(onClickLabel = "Ver o dia", role = Role.Button, onClick = show).clearAndSetSemantics { contentDescription = spoken; role = Role.Button; onClick("Ver o dia") { show(); true } }
}

/** As últimas quatro semanas: os dias, o foco e o que pede um ajuste na rotina. */
@Composable
fun MonthPage() {
    val store = LocalStore.current
    val router = LocalRouter.current
    val data = store.data
    val clock = store.clock
    val now = store.time()
    val days = (RHYTHM_DAYS - 1 downTo 0).map { clock.adding(-it, store.today) }
    val good = days.count { (data.score(it) ?: 0.0) >= GOOD_DAY }

    Section(if (good == 1) "1 dia bom" else "$good dias bons", footer = "Quanto mais forte a cor, mais do dia você cumpriu. Verde é dia bom; a lua é folga. Toque em um dia para ver ou corrigir.") {
        Column(Modifier.fillMaxWidth().background(accents.card, segment(0, 1)).padding(16.dp), Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                days.take(7).forEach { Text(shortWeekday(clock.weekday(it)), Modifier.weight(1f), style = type.labelMedium, color = colors.onSurfaceVariant, textAlign = TextAlign.Center) }
            }
            days.chunked(7).forEach { week ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    week.forEach { day ->
                        val score = data.score(day)
                        val off = data.log(day).off
                        val color = if ((score ?: 0.0) >= GOOD_DAY) accents.good else colors.primary
                        val spoken = "${day.takeLast(2)}: ${score?.let { "${(it * 100).toInt()} por cento" } ?: if (off) "folga" else "sem registro"}"
                        Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(12.dp))
                            .background(if (score == null) colors.surfaceContainerHighest.copy(alpha = .5f) else color.copy(alpha = .15f + .85f * score.toFloat().coerceIn(0f, 1f)))
                            .pastDay(day, score != null && day != store.today, spoken), Alignment.Center) {
                            if (off) Icon(Icons.NightFill, null, Modifier.size(16.dp), tint = colors.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }

    val week = data.focusMinutes(0, now, clock)
    val before = data.focusMinutes(1, now, clock)
    if (week + before > 0) Section("Foco") {
        Cell {
            Icon(Icons.Timer, null, tint = colors.primary)
            Texts("${durationText(week)} nos últimos 7 dias", when {
                before == 0 -> "Sem foco na semana anterior"
                week == before -> "Igual à semana anterior"
                week > before -> "${durationText(week - before)} a mais que na semana anterior"
                else -> "${durationText(before - week)} a menos que na semana anterior"
            })
        }
    }

    val loads = data.loadProgress(now, clock)
    if (loads.isNotEmpty()) Section("Cargas") {
        loads.forEachIndexed { i, l ->
            Cell(i, loads.size) {
                Text(l.name, Modifier.weight(1f), style = type.titleMedium)
                val change = l.last - l.first
                Text(if (change == 0) kgText(l.last) else "${kgText(l.first)} → ${kgText(l.last)}", style = type.bodyLarge.tabular(), color = if (change > 0) accents.good else colors.onSurfaceVariant)
            }
        }
    }

    val list = data.rhythm(now, clock)
    if (list.isNotEmpty()) Section("Seu ritmo", footer = "O que menos aconteceu vem primeiro. Toque para mudar o horário ou os dias.") {
        list.forEachIndexed { i, r ->
            Cell(i, list.size, onClick = { router.sheet = null; router.cover = Cover.EditBlock(r.block, clock.weekday(store.today)) }, clickLabel = "Editar") {
                CategoryIcon(r.block.category)
                Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                    Row {
                        Text(r.block.title, Modifier.weight(1f), style = type.titleMedium)
                        Text("${r.done} de ${r.planned}", style = type.bodyLarge.tabular(), color = colors.onSurfaceVariant)
                    }
                    ProgressLine(r.done.toFloat() / r.planned, accents.of(r.block.category))
                    r.usual?.let { usual ->
                        Text("Marcado às ${hhmm(r.block.startMinute)}, você costuma começar às ${hhmm(usual)}", style = type.bodyMedium, color = colors.tertiary)
                        // Aceita a hora de sempre, em todos os dias do bloco.
                        FilledTonalButton({
                            store.apply { now, clock -> saveBlock(r.block.copy(startMinute = usual), null, now, clock) }
                            router.say("${r.block.title} às ${hhmm(usual)}.") { store.apply { now, clock -> saveBlock(r.block, null, now, clock) } }
                        }, Modifier.heightIn(min = 48.dp)) { Text("Mudar para ${hhmm(usual)}") }
                    }
                }
            }
        }
    } else Text("Com três dias de uso, aparece aqui o que você mais cumpre e o que pede um ajuste.", Modifier.padding(16.dp), style = type.bodyLarge, color = colors.onSurfaceVariant)

    // Todas as notas, mesmo as de antes das quatro semanas.
    val notes = data.notes(store.today)
    var shown by remember { mutableIntStateOf(10) }
    if (notes.isNotEmpty()) Section("Notas") {
        val count = minOf(shown, notes.size) + if (notes.size > shown) 1 else 0
        notes.take(shown).forEachIndexed { i, day ->
            Cell(i, count, onClick = { router.sheet = Sheet.Past(day) }, clickLabel = "Ver o dia") {
                Column(Modifier.weight(1f)) {
                    Text(LocalDate.parse(day).text("EEEE, d 'de' MMM").replaceFirstChar { it.uppercaseChar() }, style = type.bodyMedium, color = colors.onSurfaceVariant)
                    Text(data.log(day).note, style = type.bodyLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (notes.size > shown) Cell(count - 1, count, onClick = { shown += 30 }) { Text("Mostrar mais", style = type.bodyLarge, color = colors.primary) }
    }
}

/** Quanto já foi, em uma linha fina. */
@Composable
internal fun ProgressLine(value: Float, color: Color) = Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(color.copy(alpha = .2f))) {
    Box(Modifier.fillMaxWidth(value.coerceIn(0f, 1f)).height(6.dp).clip(CircleShape).background(color))
}
