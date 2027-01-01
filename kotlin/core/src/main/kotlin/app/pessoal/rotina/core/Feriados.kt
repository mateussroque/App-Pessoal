package app.pessoal.rotina.core

import java.time.LocalDate
import java.time.MonthDay
import java.util.UUID

private val FIXED = mapOf(
    MonthDay.of(1, 1) to "Ano-Novo", MonthDay.of(4, 21) to "Tiradentes", MonthDay.of(5, 1) to "Dia do Trabalho",
    MonthDay.of(9, 7) to "Independência", MonthDay.of(10, 12) to "Nossa Senhora Aparecida", MonthDay.of(11, 2) to "Finados",
    MonthDay.of(11, 15) to "Proclamação da República", MonthDay.of(11, 20) to "Consciência Negra", MonthDay.of(12, 25) to "Natal",
)
private val FROM_EASTER = mapOf(-48L to "Carnaval", -47L to "Carnaval", -2L to "Sexta-feira Santa", 60L to "Corpus Christi")

/** Feriado nacional, mais Carnaval e Corpus Christi, que muitas empresas dão. Calculado no aparelho, para qualquer ano. */
fun holiday(key: DayKey): String? {
    val day = LocalDate.parse(key)
    return FIXED[MonthDay.from(day)] ?: FROM_EASTER[day.toEpochDay() - easter(day.year).toEpochDay()]
}

/** Domingo de Páscoa no calendário gregoriano. */
private fun easter(year: Int): LocalDate {
    val a = year % 19; val b = year / 100; val c = year % 100
    val h = (19 * a + b - b / 4 - (b - (b + 8) / 25 + 1) / 3 + 15) % 30
    val l = (32 + 2 * (b % 4) + 2 * (c / 4) - h - c % 4) % 7
    val n = h + l - 7 * ((a + 11 * h + 22 * l) / 451) + 114
    return LocalDate.of(year, n / 31, n % 31 + 1)
}

/** O trabalho de um feriado, que sai ou volta com um toque. [removed]: já saiu, e o toque o traz de volta. */
data class HolidayOffer(val name: String, val blocks: List<UUID>, val removed: Boolean)

/** null = não é feriado, é folga ou não há trabalho em aberto. O que já foi marcado, ou está no timer, fica. */
fun AppData.holidayOffer(key: DayKey, clock: DayClock): HolidayOffer? {
    val log = log(key)
    val name = holiday(key)
    if (log.off || name == null) return null
    val work = blocksOn(key, clock).filter { it.category.id == Category.TRABALHO.id && it.id !in log.status && session?.blockID != it.id }
    if (work.isNotEmpty()) return HolidayOffer(name, work.map { it.id }, false)
    return blocks.filter { it.id in log.removed }.map { it.id }.ifEmpty { null }?.let { HolidayOffer(name, it, true) }
}

/** Tira blocos só deste dia: não avisam e não contam, ao contrário de pular. A rotina da semana não muda. */
fun AppData.setRemoved(ids: List<UUID>, removed: Boolean, key: DayKey): AppData =
    onDay(key) { copy(removed = if (removed) this.removed + ids else this.removed - ids.toSet()) }
