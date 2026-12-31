package app.pessoal.rotina.core

import java.time.Instant

// Passos com tempo próprio. Mesmas regras de Core/Sources/RotinaCore/Steps.swift.

private val TIME = Regex("""(\d{1,3})\s*(horas?|h|minutos?|min|segundos?|seg|s)(?:(\d{2})(?!\d)|\s*(?:e\s+)?(\d{1,2})\s*(minutos?|min|segundos?|seg|s))?(?!\p{L})""", RegexOption.IGNORE_CASE)
/** Depois destas palavras vem a hora do relógio: "ligar às 18h". */
private val CLOCK_WORDS = setOf("às", "as", "das", "até", "ate", "à", "a", "ao")
private const val LONGEST = 4 * 3600
private fun unit(text: String) = when (text.first().lowercaseChar()) { 'h' -> 3600; 'm' -> 60; else -> 1 }

/** "Alongar 5 min" = 300, "Caminhar 1h30" = 5400. "Prancha 3x 30 s" não: são séries, e quem conta é a pessoa. */
fun stepSeconds(step: String): Int? = TIME.findAll(step).firstNotNullOfOrNull { m ->
    val before = step.substring(0, m.range.first).trimEnd()
    if (before.isNotEmpty() && (before.last().isDigit() || before.last() in "xX×.,:")) return@firstNotNullOfOrNull null
    val big = unit(m.groupValues[2])
    if (big == 3600 && before.takeLastWhile { it.isLetter() }.lowercase() in CLOCK_WORDS) return@firstNotNullOfOrNull null
    val small = if (m.groupValues[5].isEmpty()) big / 60 else unit(m.groupValues[5]).takeIf { it < big } ?: 0
    val rest = (m.groupValues[3] + m.groupValues[4]).toIntOrNull() ?: 0
    (m.groupValues[1].toInt() * big + rest * small).takeIf { it in 1..LONGEST }
}

/** O passo da vez no timer. [remaining] e [total] só existem quando ele tem tempo próprio. */
data class StepClock(val index: Int, val text: String, val remaining: Double?, val total: Int?)

private fun AppData.timedSteps(clock: DayClock): Triple<ActiveSession, List<String>, Set<Int>>? {
    val s = session ?: return null
    val steps = blocks.firstOrNull { it.id == s.blockID }?.steps?.takeIf { list -> list.any { stepSeconds(it) != null } } ?: return null
    return Triple(s, steps, log(clock.key(s.startedAt)).stepsDone[s.blockID].orEmpty())
}

/** null = sem passos com tempo, ou todos feitos. */
fun AppData.stepClock(now: Instant, clock: DayClock): StepClock? {
    val (s, steps, done) = timedSteps(clock) ?: return null
    val i = steps.indices.firstOrNull { it !in done } ?: return null
    val total = stepSeconds(steps[i])
    return StepClock(i, steps[i], total?.let { maxOf(0.0, it + (s.stepFrom ?: 0.0) - s.elapsed(now)) }, total)
}

/** Para a notificação fixa: "Aquecer 5 min, até 18:05". O passo sem tempo vai até o fim do timer. null = bloco sem passos em aberto. */
fun AppData.stepLine(now: Instant, clock: DayClock): String? {
    val s = session?.takeIf { it.blockID != null } ?: return null
    val done = log(clock.key(s.startedAt)).stepsDone[s.blockID].orEmpty()
    val step = blocks.firstOrNull { it.id == s.blockID }?.steps?.withIndex()?.firstOrNull { it.index !in done }?.value ?: return null
    val until = stepClock(now, clock)?.remaining?.let { minOf(now.plusSec(it), s.endDate) } ?: s.endDate
    return "$step, até ${hhmm(clock.minute(until))}"
}

/** Marca ou desmarca um passo durante o timer. O tempo do próximo começa agora. */
fun AppData.tapStep(index: Int, now: Instant, clock: DayClock): AppData {
    val s = session?.takeIf { it.blockID != null } ?: return this
    val d = toggleStep(s.blockID!!, index, clock.key(s.startedAt))
    return if (d.stepClock(now, clock)?.index == stepClock(now, clock)?.index) d else d.copy(session = s.copy(stepFrom = s.elapsed(now)))
}

/** O passo cujo tempo acabou se marca sozinho e passa a vez. */
fun AppData.advanceSteps(now: Instant, clock: DayClock): AppData {
    val step = stepClock(now, clock)?.takeIf { it.remaining == 0.0 } ?: return this
    val s = session!!
    return toggleStep(s.blockID!!, step.index, clock.key(s.startedAt))
        .copy(session = s.copy(stepFrom = (s.stepFrom ?: 0.0) + step.total!!)).advanceSteps(now, clock)
}

/** Quando cada passo com tempo acaba, até chegar em um sem tempo, que espera o toque. O texto é o do passo seguinte. */
internal fun AppData.stepEnds(clock: DayClock): List<Pair<Instant, String?>> {
    val (s, steps, done) = timedSteps(clock) ?: return emptyList()
    val left = steps.indices.filter { it !in done }
    var at = s.stepFrom ?: 0.0
    return left.withIndex().map { (n, i) -> stepSeconds(steps[i]) to left.getOrNull(n + 1)?.let(steps::get) }
        .takeWhile { it.first != null }.map { (seconds, next) ->
            at += seconds!!
            s.startedAt.plusSec(s.pausedSeconds + at) to next
        }
}

/** O timer do bloco cobre pelo menos a soma dos passos. */
val RoutineBlock.timerSeconds: Double get() = maxOf(focusMinutes * 60, steps.sumOf { stepSeconds(it) ?: 0 }).toDouble()
