package app.pessoal.rotina.core

import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import kotlinx.serialization.Serializable

// Mesmas regras de Core/Sources/RotinaCore/Repeat.swift.

/** De quando em quando a tarefa volta: em dias da semana ([days]) ou a cada tantos meses ([months]: 1 = mês, 12 = ano). */
@Serializable
data class TaskRepeat(val days: Set<Int> = emptySet(), val months: Int = 0,
    /** O dia que vale nos meses que o têm: quem paga dia 31 paga dia 28 em fevereiro e volta ao 31. */
    val monthDay: Int? = null) {
    companion object {
        val DAILY = TaskRepeat((1..7).toSet())
        val WORKDAYS = TaskRepeat((2..6).toSet())
        val MONTHLY = TaskRepeat(months = 1)
        val YEARLY = TaskRepeat(months = 12)
    }
}

fun repeatText(r: TaskRepeat): String = when {
    r.days.isEmpty() -> if (r.months == 12) "Todo ano" else "Todo mês"
    r.days == TaskRepeat.WORKDAYS.days -> "Dias úteis"
    r.days.size == 1 -> listOf("Todo domingo", "Toda segunda", "Toda terça", "Toda quarta", "Toda quinta", "Toda sexta", "Todo sábado")[r.days.first() - 1]
    else -> weekdaysText(r.days)
}

/** As escolhas do editor. O que foi dito de outro jeito ("terça e quinta") entra também. */
fun WorkTask.repeatOptions(clock: DayClock): List<TaskRepeat> {
    val usual = listOfNotNull(TaskRepeat.DAILY, TaskRepeat.WORKDAYS, dueDay?.let { TaskRepeat(setOf(clock.weekday(it))) }, TaskRepeat.MONTHLY, TaskRepeat.YEARLY)
    val now = repeats ?: return usual
    return if (usual.any { repeatText(it) == repeatText(now) }) usual.map { if (repeatText(it) == repeatText(now)) now else it } else usual + now
}

/** A próxima vez, sempre depois de hoje: quem se atrasou não recebe uma pilha de tarefas iguais. */
fun WorkTask.next(today: DayKey, clock: DayClock, now: Instant): WorkTask? {
    val due = dueDay ?: return null
    val r = repeats ?: return null
    val from = maxOf(due, today)
    fun on(day: DayKey, repeat: TaskRepeat) = copy(id = id.following, dueDay = day, doneAt = null, createdAt = now, repeats = repeat, items = items?.map { it.copy(done = false) })
    if (r.days.isNotEmpty()) return (1..7).map { clock.adding(it, from) }.firstOrNull { clock.weekday(it) in r.days }?.let { on(it, r) }
    if (r.months < 1) return null
    val d = LocalDate.parse(due)
    val wanted = if (d.dayOfMonth == d.lengthOfMonth()) maxOf(r.monthDay ?: 0, d.dayOfMonth) else d.dayOfMonth
    var month = d.withDayOfMonth(1)
    while (true) {
        month = month.plusMonths(r.months.toLong())
        val day = month.withDayOfMonth(minOf(wanted, month.lengthOfMonth())).toString()
        if (day > from) return on(day, r.copy(monthDay = wanted))
    }
}

/** Sempre o mesmo para a mesma tarefa: dois aparelhos que a concluem criam uma próxima só. */
val UUID.following: UUID get() = UUID(mostSignificantBits, leastSignificantBits + 1)

/** Muda a data. Quem repete em um dia da semana passa a repetir no dia novo. */
fun WorkTask.dated(day: DayKey?, clock: DayClock): WorkTask = when {
    day == null -> copy(dueDay = null, dueMinute = null, repeats = null)
    repeats?.days?.size == 1 -> copy(dueDay = day, repeats = TaskRepeat(setOf(clock.weekday(day))))
    else -> copy(dueDay = day)
}

private const val KEPT_DAYS = 60

/** Concluir uma tarefa que repete cria a próxima; desfazer a tira, se ainda estiver aberta. */
fun AppData.setTask(id: UUID, done: Boolean, now: Instant, clock: DayClock): AppData {
    val task = tasks.firstOrNull { it.id == id } ?: return this
    var list = tasks.map { if (it.id == id) it.copy(doneAt = if (done) now else null) else it }
    if (task.repeats != null) {
        if (!done) list = list.filterNot { it.id == id.following && it.doneAt == null }
        else if (task.doneAt == null) {
            val old = now.minusSeconds(KEPT_DAYS * 86_400L)
            list = list.filterNot { it.repeats != null && it.doneAt != null && it.doneAt < old }
            task.next(clock.key(now), clock, now)?.takeIf { n -> list.none { it.id == n.id } }?.let { list = list + it }
        }
    }
    return copy(tasks = list)
}
