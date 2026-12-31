package app.pessoal.rotina.core

import java.time.Instant

// Carga de cada exercício. Mesmas regras de Core/Sources/RotinaCore/Loads.swift.

const val LOAD_STEP = 2500
const val MAX_LOAD = 500_000
private val SERIES = Regex("""\d+\s*[xX×]\s*\d+""")

/** "Supino reto 4x10" = "supino reto": mudar as séries não perde o histórico. null = não é exercício de séries. */
fun exerciseName(step: String): String? = SERIES.find(step)?.let {
    // "Supino 4x10" ou "4x10 supino".
    listOf(step.substring(0, it.range.first), step.substring(it.range.last + 1))
}?.map { part -> part.trim { it in " \t\u00a0-–—:•·,." }.lowercase() }?.firstOrNull { it.isNotEmpty() }

fun kgText(grams: Int): String {
    val decimal = grams % 1000 / 100
    return "${grams / 1000}${if (decimal == 0) "" else ",$decimal"} kg"
}

/** A carga usada em [key] ou, sem ela, a última antes. */
fun AppData.lastLoad(exercise: String, key: DayKey): Int? = days[key]?.loads?.get(exercise)
    ?: days.filter { it.key < key && exercise in it.value.loads }.maxByOrNull { it.key }?.value?.loads?.get(exercise)

/** 0 = tira a carga do dia. */
fun AppData.setLoad(exercise: String, grams: Int, key: DayKey): AppData = onDay(key) {
    copy(loads = if (grams <= 0) loads - exercise else loads + (exercise to minOf(grams, MAX_LOAD)))
}

/** Da primeira à última carga nas últimas quatro semanas. */
data class LoadProgress(val name: String, val first: Int, val last: Int)

fun AppData.loadProgress(now: Instant, clock: DayClock): List<LoadProgress> {
    val today = clock.key(now)
    val logs = (RHYTHM_DAYS - 1 downTo 0).mapNotNull { days[clock.adding(-it, today)]?.loads }
    return logs.flatMap { it.keys }.distinct().sorted().map { name ->
        val used = logs.mapNotNull { it[name] }
        LoadProgress(name.replaceFirstChar { it.uppercaseChar() }, used.first(), used.last())
    }
}
