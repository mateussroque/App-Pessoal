package app.pessoal.rotina.core

// Ver e corrigir um dia que já passou. Mesmas regras de Core/Sources/RotinaCore/History.swift.

/** O plano daquele dia, como ficou guardado: mudar a rotina depois não altera. */
fun AppData.pastBlocks(key: DayKey): List<RoutineBlock> {
    val log = log(key)
    return blocks.filter { it.id in log.plannedIDs }.map { b -> log.moves[b.id]?.let { b.copy(startMinute = it) } ?: b }.sortedWith(dayOrder)
}

/** Um copo que ficou sem anotar. Sem saber a hora, conta a partir do meio-dia. */
fun AppData.addForgottenWater(ml: Int, key: DayKey, clock: DayClock): AppData {
    val log = log(key)
    val last = maxOf(log.water.lastOrNull()?.at ?: clock.date(key, 0), clock.date(key, 12 * 60))
    return if (ml <= 0) this else copy(days = days + (key to log.copy(water = log.water + WaterEntry(ml, last.plusSeconds(1)))))
}

fun AppData.removeWater(key: DayKey): AppData = log(key).let { copy(days = days + (key to it.copy(water = it.water.dropLast(1)))) }
