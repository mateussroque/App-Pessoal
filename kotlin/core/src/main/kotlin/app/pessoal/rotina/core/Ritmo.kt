package app.pessoal.rotina.core

import java.time.Instant

// Mesmas regras de Core/Sources/RotinaCore/Rhythm.swift.

const val RHYTHM_DAYS = 28

/** Como um bloco foi nas últimas semanas. [usual]: a hora em que a pessoa costuma começar, quando é bem diferente da marcada. */
data class Rhythm(val block: RoutineBlock, val done: Int, val planned: Int, val usual: Int?)

/** O que menos aconteceu vem primeiro. Hoje só conta o que já foi resolvido; folga não conta. */
fun AppData.rhythm(now: Instant, clock: DayClock): List<Rhythm> {
    val today = clock.key(now)
    val window = (0 until RHYTHM_DAYS).map { clock.adding(-it, today) }.mapNotNull { key -> days[key]?.takeIf { !it.off }?.let { key to it } }
    return blocks.filter { it.isActive }.mapNotNull { b ->
        val planned = window.filter { (key, log) -> b.id in log.plannedIDs && (key != today || log.status[b.id] != null) }
        if (planned.size < 3) return@mapNotNull null
        Rhythm(b, planned.count { (_, log) -> (log.status[b.id]?.points ?: 0.0) > 0 }, planned.size, usual(b, window.map { it.second }, clock))
    }.sortedWith(compareBy({ it.done.toDouble() / it.planned }, { DayClock.order(it.block.startMinute) }, { it.block.id.toString() }))
}

private fun AppData.usual(b: RoutineBlock, logs: List<DayLog>, clock: DayClock): Int? {
    // Dois blocos com o mesmo nome: não dá para saber de qual foi o timer.
    if (blocks.count { it.title == b.title } > 1) return null
    val starts = logs.flatMap { it.sessions }.filter { it.title == b.title }.map { DayClock.order(clock.minute(it.at)) }.sorted()
    if (starts.size < 3) return null
    val middle = (starts[starts.size / 2] + 2) / 5 * 5
    return if (Math.abs(middle - DayClock.order(b.startMinute)) >= 30) middle % 1440 else null
}

/** Minutos de foco de uma semana: 0 = a que termina hoje, 1 = a anterior. */
fun AppData.focusMinutes(weeksAgo: Int, now: Instant, clock: DayClock): Int {
    val today = clock.key(now)
    return (0 until 7).sumOf { d -> log(clock.adding(-(weeksAgo * 7 + d), today)).sessions.sumOf { it.minutes } }
}
