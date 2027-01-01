@file:OptIn(ExperimentalLayoutApi::class)

package app.pessoal.rotina.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.pessoal.rotina.core.APP_NAME
import app.pessoal.rotina.core.BlockStatus
import app.pessoal.rotina.core.DayClock
import app.pessoal.rotina.core.DayKey
import app.pessoal.rotina.core.RoutineBlock
import app.pessoal.rotina.core.blocksOn
import app.pessoal.rotina.core.HolidayOffer
import app.pessoal.rotina.core.holidayOffer
import app.pessoal.rotina.core.setRemoved
import app.pessoal.rotina.core.hhmm
import app.pessoal.rotina.core.litros
import app.pessoal.rotina.core.log
import app.pessoal.rotina.core.setOff
import app.pessoal.rotina.core.timeOff
import app.pessoal.rotina.core.Shift
import app.pessoal.rotina.core.busy
import app.pessoal.rotina.core.fitMissed
import app.pessoal.rotina.core.move
import app.pessoal.rotina.core.text
import app.pessoal.rotina.core.setStatus
import app.pessoal.rotina.core.status
import app.pessoal.rotina.core.streak
import app.pessoal.rotina.core.taskOrder
import app.pessoal.rotina.core.tasksForToday
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlinx.coroutines.launch

val BlockStatus.label: String get() = when (this) {
    BlockStatus.DONE -> "Feito"
    BlockStatus.OFF_PLAN -> "Fora do plano"
    BlockStatus.SKIPPED -> "Pulado"
}

private sealed interface Entry {
    val start: Instant
    val end: Instant
    data class Block(val b: RoutineBlock, override val start: Instant, override val end: Instant, val status: BlockStatus?) : Entry
    data class Event(val e: CalendarEvent) : Entry {
        override val start get() = e.start
        override val end get() = e.end
    }
}

/** O que falta vem primeiro; o que já foi resolvido sai do caminho. */
private class Groups(all: List<Entry>, now: Instant, running: UUID?) {
    val done = mutableListOf<Entry>()
    val allDay = mutableListOf<Entry>()
    val next = mutableListOf<Entry>()
    val current = mutableListOf<Entry>()
    val missed = mutableListOf<Entry>()

    init {
        for (e in all) when {
            e is Entry.Block && e.status != null -> done
            e is Entry.Event && e.e.allDay -> allDay
            // Com o timer ligado, é o que está acontecendo, mesmo fora do horário.
            e is Entry.Block && e.b.id == running -> current
            e.start > now -> next
            e.end > now -> current
            e is Entry.Block -> missed
            else -> done
        } += e
    }
}

@Composable
fun TodayScreen(inner: PaddingValues) {
    val store = LocalStore.current
    val router = LocalRouter.current
    val host = LocalHost.current
    val now by rememberNow(60_000)
    val data = store.data
    val clock = store.clock
    val today = clock.key(now)
    var events by remember { mutableStateOf(emptyList<CalendarEvent>()) }
    LaunchedEffect(today, data.settings.calendarEnabled, router.resumed) {
        val from = clock.date(today, DayClock.CUTOFF_MINUTE)
        val to = clock.date(clock.adding(1, today), DayClock.CUTOFF_MINUTE)
        events = if (data.settings.calendarEnabled) host.calendar?.events(from, to).orEmpty() else emptyList()
    }

    val blocks = data.blocksOn(today, clock)
    val groups = Groups((blocks.map {
        val start = clock.date(today, it.startMinute)
        Entry.Block(it, start, start.plusSeconds(it.durationMinutes * 60L), data.status(it.id, today))
    } + events.map(Entry::Event)).sortedBy { it.start }, now, data.session?.blockID)
    val tasks = data.tasksForToday(today)
    val overdue = data.tasks.count { it.doneAt == null && (it.dueDay ?: "9999") < today }

    @Composable fun list(title: String, entries: List<Entry>) {
        if (entries.isNotEmpty()) Section(title) { entries.forEachIndexed { i, e -> EntryRow(e, i, entries.size, events) } }
    }

    Page(null, inner) {
        Header(now, groups.missed.size + overdue, blocks)
        Notices()
        data.holidayOffer(today, clock)?.let { Section { HolidayCell(it, today) } }
        list("Agora", groups.current)
        if (groups.missed.isNotEmpty()) {
            val fits = data.fitMissed(now, clock, events.filter { !it.allDay }.mapNotNull { clock.busy(it.start, it.end, today) })
            val count = groups.missed.size + if (fits.isEmpty()) 0 else 1
            Section("Ficou em aberto") {
                groups.missed.forEachIndexed { i, e -> EntryRow(e, i, count, events) }
                if (fits.isNotEmpty()) FitMissed(fits, count - 1, count)
            }
        }
        list("A seguir", groups.next)
        list("Dia todo", groups.allDay)
        if (tasks.isNotEmpty()) Section("Tarefas") { tasks.forEachIndexed { i, t -> key(t.id) { TaskRow(t, i, tasks.size) } } }
        // Duas horas antes de dormir, o amanhã já aparece para ser preparado.
        val windDown = clock.date(today, data.settings.sleepMinute).minusSeconds(7200)
        if (now >= windDown || data.log(today).note.isNotEmpty()) Section("Seu dia") { NoteCell(today, "Como foi o dia?") }
        if (groups.current.isEmpty() && groups.next.isEmpty() || now >= windDown) Tomorrow()
        if (groups.done.isNotEmpty()) Resolved(groups.done, events)
        Section {
            Cell(0, 2, onClick = { router.focus(data.session != null) }) {
                Icon(Icons.Timer, null, tint = colors.primary)
                Text(if (data.session == null) "Foco livre" else "Abrir timer", style = type.bodyLarge)
            }
            DayOff()
        }
    }
}

/** Reorganiza o que passou nos horários livres de hoje. Mostra como fica antes de mudar. */
@Composable
private fun FitMissed(fits: List<Shift>, index: Int, count: Int) {
    val store = LocalStore.current
    var asking by remember { mutableStateOf(false) }
    Cell(index, count, onClick = { asking = true }) {
        Icon(Icons.Fit, null, Modifier.padding(horizontal = 8.dp), tint = colors.primary)
        Text("Encaixar no resto do dia", style = type.bodyLarge, color = colors.primary)
    }
    if (asking) OptionsDialog("Encaixar no resto do dia?", "Nos horários livres de hoje, sem mexer no que já está marcado:\n\n${fits.text}",
        listOf("Encaixar" to { store.apply { now, clock -> move(fits, clock.key(now)) } })) { asking = false }
}

@Composable
private fun Header(now: Instant, missed: Int, blocks: List<RoutineBlock>) {
    val store = LocalStore.current
    val log = store.data.log(store.today)
    val done = blocks.count { log.status[it.id] == BlockStatus.DONE || log.status[it.id] == BlockStatus.OFF_PLAN }
    val streak = store.data.streak(now, store.clock)
    Row(Modifier.padding(start = 4.dp, top = 20.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Plumb(missed)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(LocalDate.parse(store.today).text("EEEE, d 'de' MMMM"), style = type.titleSmall, color = colors.onSurfaceVariant)
            Text(when {
                missed > 0 -> "$missed em aberto"
                log.off -> "Dia de folga"
                blocks.isEmpty() -> "Dia livre"
                else -> "No prumo"
            }, style = type.displaySmall)
            FlowRow(Modifier.padding(top = 4.dp), Arrangement.spacedBy(14.dp), Arrangement.spacedBy(4.dp)) {
                if (blocks.isNotEmpty()) Stat(Icons.CheckCircle, colors.primary, "$done de ${blocks.size}")
                Stat(Icons.Drop, accents.water, "${litros(log.waterMl)} de ${litros(store.data.settings.waterGoalMl)}")
                if (streak > 1) Stat(Icons.Fire, accents.streak, "$streak dias seguidos")
            }
        }
    }
}

@Composable
private fun Stat(icon: ImageVector, color: Color, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(18.dp), tint = color)
        Text(text, style = type.titleSmall)
    }
}

@Composable
private fun Notices() {
    val store = LocalStore.current
    val host = LocalHost.current
    val router = LocalRouter.current
    val scope = rememberCoroutineScope()
    store.problem?.let {
        Section { Cell(color = colors.errorContainer) { Icon(Icons.Warning, null, tint = colors.onErrorContainer); Text(it, color = colors.onErrorContainer) } }
    }
    // Lido de novo a cada volta ao app.
    val on = remember(router.resumed) { host.notificationsOn }
    if (!on) Section(footer = "Sem permissão de notificações, o $APP_NAME não consegue te avisar.") {
        Cell(onClick = { scope.launch { host.askNotifications(); router.resumed++; store.refresh() } }, color = colors.primaryContainer) {
            Icon(Icons.BellFill, null, tint = colors.onPrimaryContainer)
            Text("Ativar lembretes", style = type.titleMedium, color = colors.onPrimaryContainer)
        }
    }
}

@Composable
private fun EntryRow(entry: Entry, index: Int, count: Int, events: List<CalendarEvent>) {
    val store = LocalStore.current
    val router = LocalRouter.current
    val zone = store.clock.zone
    fun time(i: Instant) = i.atZone(zone).toLocalTime().let { hhmm(it.hour * 60 + it.minute) }
    val span = "${time(entry.start)} – ${time(entry.end)}"
    when (entry) {
        is Entry.Event -> Cell(index, count) {
            Icon(Icons.Event, null, Modifier.padding(8.dp), tint = colors.onSurfaceVariant)
            Texts(entry.e.title, if (entry.e.allDay) "Dia todo" else span)
        }
        is Entry.Block -> {
            val b = entry.b
            val status = entry.status
            val conflict = if (status == null) events.firstOrNull { !it.allDay && it.start < entry.end && it.end > entry.start } else null
            val moved = if (b.id in store.data.log(store.today).moves) " · só hoje" else ""
            Cell(index, count, onClick = { router.sheet = Sheet.Block(b.id, store.today) }, clickLabel = "Adiar, pular ou editar") {
                Handed(target = {
                    Check(b.title, status != null, if (status == BlockStatus.SKIPPED) colors.outline else accents.of(b.category),
                        if (status == BlockStatus.SKIPPED) Icons.Skip else Icons.Check) {
                        if (status != null) store.apply { _, _ -> setStatus(b.id, null, store.today) } else store.complete(b.id)
                    }
                }) {
                    CategoryIcon(b.category)
                    Column(Modifier.weight(1f)) {
                        Text(b.title, style = type.titleMedium, color = if (status == null) colors.onSurface else colors.onSurfaceVariant)
                        Text(if (status == null || status == BlockStatus.DONE) span + moved else status.label, style = type.bodyMedium, color = colors.onSurfaceVariant)
                        if (conflict != null) Text("Bate com ${conflict.title}", style = type.bodySmall, color = colors.tertiary)
                    }
                }
            }
        }
    }
}

@Composable
private fun Resolved(done: List<Entry>, events: List<CalendarEvent>) {
    var open by remember { mutableStateOf(false) }
    Section(modifier = Modifier.animateContentSize()) {
        val count = if (open) done.size + 1 else 1
        Cell(0, count, onClick = { open = !open }, clickLabel = if (open) "Recolher" else "Mostrar") {
            Icon(Icons.CheckCircle, null, tint = accents.good)
            Text(if (done.all { it is Entry.Event }) "Compromissos que já passaram" else "Resolvidos", Modifier.weight(1f), style = type.bodyLarge)
            Text("${done.size}", style = type.titleMedium, color = colors.onSurfaceVariant)
        }
        if (open) done.forEachIndexed { i, e -> EntryRow(e, i + 1, count, events) }
    }
}

/** Quando o dia acabou (ou ainda nem começou), a tela mostra o que vem amanhã. */
@Composable
private fun Tomorrow() {
    val store = LocalStore.current
    val router = LocalRouter.current
    val day = store.clock.adding(1, store.today)
    val blocks = store.data.blocksOn(day, store.clock).filter { store.data.status(it.id, day) == null }
    val tasks = store.data.tasks.filter { it.doneAt == null && it.dueDay == day }.sortedWith(taskOrder)
    val offer = store.data.holidayOffer(day, store.clock)
    val first = if (offer == null) 0 else 1
    val count = first + blocks.size + tasks.size
    if (count > 0) Section("Amanhã") {
        if (offer != null) HolidayCell(offer, day, count)
        blocks.forEachIndexed { i, b ->
            Cell(first + i, count, onClick = { router.sheet = Sheet.Block(b.id, day) }) {
                CategoryIcon(b.category)
                Text(b.title, Modifier.weight(1f), style = type.titleMedium)
                Text(hhmm(b.startMinute), style = type.bodyLarge, color = colors.onSurfaceVariant)
            }
        }
        tasks.forEachIndexed { i, t -> TaskRow(t, first + blocks.size + i, count, showsDay = false) }
    }
}

/** No feriado, um toque tira o trabalho daquele dia. */
@Composable
private fun HolidayCell(offer: HolidayOffer, day: DayKey, count: Int = 1) {
    val store = LocalStore.current
    val router = LocalRouter.current
    val whose = if (day == store.today) "de hoje" else "de amanhã"
    fun set(out: Boolean) = store.apply { _, _ -> setRemoved(offer.blocks, out, day) }
    Cell(0, count, onClick = {
        set(!offer.removed)
        router.say(if (offer.removed) "O trabalho voltou." else "Trabalho $whose retirado.") { set(offer.removed) }
    }) {
        Icon(if (offer.removed) Icons.Undo else Icons.Event, null, tint = colors.primary)
        Text(if (offer.removed) "Voltar com o trabalho $whose" else "${offer.name}: tirar o trabalho $whose", style = type.bodyLarge)
    }
}

private fun dayText(day: DayKey) = LocalDate.parse(day).text("d 'de' MMM").trimEnd('.')

@Composable
private fun DayOff() {
    val store = LocalStore.current
    val router = LocalRouter.current
    var asking by remember { mutableStateOf(false) }
    var canceling by remember { mutableStateOf(false) }
    val next = store.data.timeOff(store.today, store.clock)
    val off = next?.start == store.today
    val rows = if (next != null && !off) 3 else 2
    if (next != null && !off) Cell(1, rows, onClick = { canceling = true }, clickLabel = "Desmarcar") {
        Icon(Icons.Event, null, tint = colors.primary)
        Text(if (next.start == next.endInclusive) "Folga em ${dayText(next.start)}" else "Folga de ${dayText(next.start)} a ${dayText(next.endInclusive)}", style = type.bodyLarge)
    }
    Cell(rows - 1, rows, onClick = { if (off) store.apply { now, clock -> setOff(0, now, clock) } else asking = true }) {
        Icon(if (off) Icons.Undo else Icons.Night, null, tint = colors.primary)
        if (off) Texts("Voltar à rotina", next!!.endInclusive.takeIf { it > store.today }?.let { "Folga até ${dayText(it)}" }) else Text("Tirar folga", style = type.bodyLarge)
    }
    // De madrugada, "hoje" ainda é o dia que começou ontem.
    val lateNight = store.clock.minute(Instant.now()) < DayClock.CUTOFF_MINUTE
    if (asking) OptionsDialog("Folga por quanto tempo?", "Os blocos saem, os avisos da rotina param e sua sequência continua. Tarefas com horário ainda avisam.",
        listOf(1, 3, 7).map { n -> (if (n > 1) "$n dias" else if (lateNight) "Só até as 04:00" else "Só hoje") to { store.apply { now, clock -> setOff(n, now, clock) } } }
            + ("Escolher as datas" to { router.sheet = Sheet.TimeOff })) { asking = false }
    if (canceling && next != null) OptionsDialog("Desmarcar essa folga?", null, listOf("Desmarcar" to {
        store.apply { now, clock -> setOff(0, now, clock) }
        router.say("Folga desmarcada.") { store.apply { _, clock -> setOff(next.start, next.endInclusive, clock) } }
    }), destructive = true) { canceling = false }
}

/** Férias ou viagem: o primeiro e o último dia fora. */
@Composable
fun ColumnScope.TimeOff() {
    val store = LocalStore.current
    val router = LocalRouter.current
    val clock = store.clock
    var first by remember { mutableStateOf(store.today) }
    var count by remember { mutableStateOf(7) }
    var picking by remember { mutableStateOf<String?>(null) }
    val last = clock.adding(count - 1, first)
    val back = LocalDate.parse(clock.adding(1, last))
    fun text(day: DayKey) = LocalDate.parse(day).text("EEE, d 'de' MMM").trimEnd('.')
    SheetBody(14.dp, { MainButton("Marcar folga", Modifier.fillMaxWidth()) { store.apply { _, c -> setOff(first, last, c) }; router.sheet = null } }) {
        SheetTitle("Dias de folga")
        Section(footer = "${if (count == 1) "1 dia" else "$count dias"}. A rotina volta dia ${back.text("d 'de' MMMM")} (${back.text("EEEE").lowercase()}).") {
            ValueCell("Do dia", text(first), 0, 2) { picking = "first" }
            ValueCell("Até", text(last), 1, 2) { picking = "last" }
        }
    }
    // Mudar o começo mantém a duração.
    if (picking == "first") DayPicker(first, { picking = null }, store.today) { first = maxOf(it, store.today) }
    if (picking == "last") DayPicker(last, { picking = null }, first) { count = (ChronoUnit.DAYS.between(LocalDate.parse(first), LocalDate.parse(it)).toInt() + 1).coerceIn(1, 60) }
}
