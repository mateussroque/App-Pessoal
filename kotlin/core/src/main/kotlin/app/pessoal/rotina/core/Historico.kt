package app.pessoal.rotina.core

// Ver e corrigir um dia que já passou. Mesmas regras de Core/Sources/RotinaCore/History.swift.

/** Os blocos que valiam naquele dia. O que foi apagado depois continua contando, sem nome nem duração. */
fun AppData.pastBlocks(key: DayKey): List<RoutineBlock> {
    val log = log(key)
    val gone = (log.plannedIDs - blocks.map { it.id }.toSet()).map {
        RoutineBlock(id = it, title = "Bloco apagado", category = Category.PESSOAL, startMinute = DayClock.CUTOFF_MINUTE - 1, durationMinutes = 0)
    }
    return (blocks.filter { it.id in log.plannedIDs } + gone).map { b -> log.moves[b.id]?.let { b.copy(startMinute = it) } ?: b }.sortedWith(dayOrder)
}

/** Um copo que ficou sem anotar. Sem saber a hora, conta a partir do meio-dia. */
fun AppData.addForgottenWater(ml: Int, key: DayKey, clock: DayClock): AppData {
    val log = log(key)
    val noon = clock.date(key, 12 * 60)
    val last = maxOf(log.water.lastOrNull()?.at ?: noon, noon)
    return if (ml <= 0) this else copy(days = days + (key to log.copy(water = log.water + WaterEntry(ml, last.plusSeconds(1)))))
}

fun AppData.removeWater(key: DayKey): AppData = log(key).let { copy(days = days + (key to it.copy(water = it.water.dropLast(1)))) }

/** Como foi o dia, nas palavras da pessoa. Texto vazio apaga. */
fun AppData.setNote(text: String, key: DayKey): AppData = text.trim().let { if (log(key).note == it) this else copy(days = days + (key to log(key).copy(note = it))) }

/** Os dias com nota antes de [before], do mais recente para o mais antigo. */
fun AppData.notes(before: DayKey): List<DayKey> = days.filter { it.key < before && it.value.note.isNotEmpty() }.keys.sortedDescending()
