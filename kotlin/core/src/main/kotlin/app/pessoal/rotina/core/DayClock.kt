package app.pessoal.rotina.core

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale

/** Dia lógico no formato "yyyy-MM-dd" (a ordem alfabética é a cronológica). */
typealias DayKey = String

/** O dia do app vira às 04:00: o que é feito de madrugada ainda conta para o dia anterior. */
class DayClock(val zone: ZoneId = ZoneId.systemDefault()) {
    fun key(now: Instant): DayKey =
        now.minusSeconds(CUTOFF_MINUTE * 60L).atZone(zone).toLocalDate().toString()

    /** Momento exato de um horário (minutos desde 00:00) dentro do dia lógico. */
    fun date(key: DayKey, minute: Int): Instant {
        val day = LocalDate.parse(key).plusDays(if (minute < CUTOFF_MINUTE) 1 else 0)
        return day.atTime(LocalTime.of(minute / 60, minute % 60)).atZone(zone).toInstant()
    }

    /** 1 = domingo … 7 = sábado, como no iPhone. */
    fun weekday(key: DayKey): Int = LocalDate.parse(key).dayOfWeek.value % 7 + 1

    fun adding(days: Int, key: DayKey): DayKey = LocalDate.parse(key).plusDays(days.toLong()).toString()

    fun minute(at: Instant): Int = at.atZone(zone).toLocalTime().let { it.hour * 60 + it.minute }

    companion object {
        const val CUTOFF_MINUTE = 240

        /** Posição do horário dentro do dia lógico (00:30 vem depois de 23:00). */
        fun order(minute: Int): Int = if (minute < CUTOFF_MINUTE) minute + 1440 else minute
    }
}

fun hhmm(minute: Int): String = "%02d:%02d".format(Locale.ROOT, minute / 60, minute % 60)

fun litros(ml: Int): String =
    if (ml < 1000) "$ml ml"
    else "%.2f".format(Locale.ROOT, ml / 1000.0).trimEnd('0').trimEnd('.').replace('.', ',') + " L"

fun plural(n: Int, one: String, many: String): String = "$n ${if (n == 1) one else many}"

internal fun Instant.plusMinutes(m: Int): Instant = plusSeconds(m * 60L)
internal fun Instant.plusSec(s: Double): Instant = plusMillis(Math.round(s * 1000))
/** Segundos de [start] até este instante. */
internal fun Instant.since(start: Instant): Double = Duration.between(start, this).toMillis() / 1000.0
