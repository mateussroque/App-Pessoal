package app.pessoal.rotina.core

import java.time.Instant
import java.util.UUID

// Mesmas regras de Core/Sources/RotinaCore/Adjust.swift.

/** Um bloco e o novo início dele, só naquele dia. */
data class Shift(val block: RoutineBlock, val minute: Int)

private val RoutineBlock.from get() = DayClock.order(startMinute)
private val RoutineBlock.until get() = from + durationMinutes
private const val LAST = 1440 + DayClock.CUTOFF_MINUTE - 5 // não passa da virada do dia

/** Para quando vai um bloco adiado. O que já passou da hora conta a partir de agora. */
fun AppData.postponed(id: UUID, minutes: Int, key: DayKey, now: Instant, clock: DayClock): Int? {
    val b = blocksOn(key, clock).firstOrNull { it.id == id } ?: return null
    val nowOrder = if (key == clock.key(now)) DayClock.order(clock.minute(now)) else 0
    return minOf(LAST, (maxOf(b.from, nowOrder) + minutes + 4) / 5 * 5) % 1440
}

/**
 * O que precisa andar junto se [id] mudar para [minute]. Cada um anda só o necessário: um intervalo livre absorve o atraso.
 * O que já acontecia ao mesmo tempo continua ao mesmo tempo. O expediente fica no lugar.
 */
fun AppData.pushed(id: UUID, minute: Int, key: DayKey, clock: DayClock): List<Shift> {
    val day = blocksOn(key, clock)
    val first = day.firstOrNull { it.id == id } ?: return emptyList()
    val delay = DayClock.order(minute) - first.from
    if (delay <= 0) return emptyList()
    class Moved(val from: Int, val until: Int, val delay: Int)
    val moved = mutableListOf(Moved(first.from, first.until, delay))
    return day.filter { it.id != id && !it.isLong && it.from >= first.from && status(it.id, key) == null && session?.blockID != it.id }
        .sortedBy { it.from }.mapNotNull { b ->
            val need = moved.maxOf { if (b.from < it.until) it.delay else it.until + it.delay - b.from }
            if (need <= 0) return@mapNotNull null
            moved += Moved(b.from, b.until, need)
            Shift(b, minOf(LAST, (b.from + need + 4) / 5 * 5) % 1440)
        }
}

/** O primeiro horário livre de [minutes] minutos entre [after] (perto da virada do dia, pode passar de 1440) e a hora de dormir. [busy] são os compromissos da agenda. */
fun AppData.freeMinute(minutes: Int, after: Int, key: DayKey, clock: DayClock, busy: List<IntRange> = emptyList(), ignoring: Set<UUID> = emptySet()): Int? {
    val taken = busy.map { DayClock.order(it.first) to DayClock.order(it.first) + (it.last - it.first) } +
        blocksOn(key, clock).filter { it.id !in ignoring && status(it.id, key) == null }.map { it.from to it.until } +
        tasks.filter { it.doneAt == null && it.dueDay == key && it.dueMinute != null }.map { DayClock.order(it.dueMinute!!).let { m -> m to m + 30 } }
    var start = (maxOf(DayClock.order(after), DayClock.order(settings.wakeMinute)) + 4) / 5 * 5
    while (start + minutes <= DayClock.order(settings.sleepMinute)) {
        val hit = taken.filter { start < it.second && it.first < start + minutes }
        if (hit.isEmpty()) return start % 1440
        start = (hit.maxOf { it.second } + 4) / 5 * 5
    }
    return null
}

/**
 * O que ficou em aberto e ainda cabe no resto do dia. Refeição não entra: café da manhã às três da tarde não é café da manhã.
 * O que acontecia dentro do expediente pode continuar dentro dele.
 */
fun AppData.fitMissed(now: Instant, clock: DayClock, busy: List<IntRange> = emptyList()): List<Shift> {
    val key = clock.key(now)
    val nowOrder = DayClock.order(clock.minute(now))
    val day = blocksOn(key, clock)
    val missed = day.filter { it.until <= nowOrder && !it.isLong && it.category != Category.REFEICAO && status(it.id, key) == null && session?.blockID != it.id }
    val gone = day.filter { it.until <= nowOrder }.map { it.id }.toSet()
    var plan = this
    return missed.mapNotNull { b ->
        val around = day.filter { it.isLong && b.from >= it.from && b.from < it.until }.map { it.id }
        // Cinco minutos de folga para a pessoa se preparar.
        plan.freeMinute(b.durationMinutes, nowOrder + 5, key, clock, busy, gone - plan.log(key).moves.keys + around)
            ?.let { plan = plan.move(b.id, it, key); Shift(b, it) }
    }
}

/** Os minutos deste dia ocupados por um compromisso. O que começou ontem ou termina amanhã conta só a parte de hoje. null = nenhum. */
fun DayClock.busy(start: Instant, end: Instant, key: DayKey): IntRange? {
    val from = maxOf(start, date(key, DayClock.CUTOFF_MINUTE))
    val until = minOf(end, date(adding(1, key), DayClock.CUTOFF_MINUTE))
    return if (from < until) minute(from).let { it..it + (until.since(from) / 60).toInt() } else null
}

fun AppData.move(shifts: List<Shift>, key: DayKey): AppData = shifts.fold(this) { d, s -> d.move(s.block.id, s.minute, key) }

/** "Treino às 18:30, Jantar às 20:00" */
val List<Shift>.text: String get() = joinToString("\n") { "${it.block.title} às ${hhmm(it.minute)}" }
