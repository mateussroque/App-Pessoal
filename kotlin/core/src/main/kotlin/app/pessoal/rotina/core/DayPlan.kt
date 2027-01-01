package app.pessoal.rotina.core

/** "50 min", "1 h", "2 h 30 min" */
fun durationText(m: Int): String = when {
    m < 60 -> "$m min"
    m % 60 == 0 -> "${m / 60} h"
    else -> "${m / 60} h ${m % 60} min"
}

/** "3 h de 10 h"; sem objetivo, só "3 h". */
fun goalText(minutes: Int, goal: Int): String = if (goal > 0) "${durationText(minutes)} de ${durationText(goal)}" else durationText(minutes)

/** Objetivos por semana oferecidos, em minutos. */
val goalOptions = listOf(1, 2, 3, 4, 5, 7, 10, 15, 20, 30, 40).map { it * 60 }

/** O dia em ordem, com os espaços livres e o que acontece dentro de outra coisa. */
sealed interface DaySlot {
    /** [during]: o que já estava acontecendo quando este começa ("Trabalho", no caso do almoço). */
    data class Block(val block: RoutineBlock, val during: String?) : DaySlot
    data class Free(val start: Int, val minutes: Int) : DaySlot
}

fun dayPlan(blocks: List<RoutineBlock>, wake: Int, sleep: Int): List<DaySlot> {
    val out = mutableListOf<DaySlot>()
    var open = listOf<Pair<String, Int>>()
    var cursor = DayClock.order(wake)
    val bed = DayClock.order(sleep).let { if (it <= cursor) it + 1440 else it }
    fun gap(end: Int) { if (end - cursor >= 30) out += DaySlot.Free(cursor % 1440, end - cursor) }
    for (b in blocks.sortedWith(dayOrder)) {
        if (!b.isActive) { out += DaySlot.Block(b, null); continue }
        val start = DayClock.order(b.startMinute)
        val end = start + b.durationMinutes
        gap(start)
        open = open.filter { it.second > start }
        out += DaySlot.Block(b, open.lastOrNull()?.first)
        open = open + (b.title to end)
        cursor = maxOf(cursor, end)
    }
    gap(bed)
    return out
}
