package app.pessoal.rotina.ui

import app.pessoal.rotina.core.AppData
import app.pessoal.rotina.core.Category
import app.pessoal.rotina.core.DayClock
import app.pessoal.rotina.core.alongside
import app.pessoal.rotina.core.currentBlock
import app.pessoal.rotina.core.hhmm
import app.pessoal.rotina.core.log
import app.pessoal.rotina.core.nextBlock
import app.pessoal.rotina.core.stepLine
import java.time.Instant
import java.util.UUID

/** O que mostrar fora do app neste instante. A notificação fixa e o widget usam o mesmo resumo. */
data class Now(
    val mode: Mode, val title: String, val detail: String, val category: Category? = null,
    val target: UUID? = null, val countdownTo: Instant? = null, val session: Instant? = null,
) {
    enum class Mode { RUNNING, PAUSED, OVER, CURRENT, NEXT, FREE }
    val isSession get() = mode <= Mode.OVER

    companion object {
        fun of(data: AppData, clock: DayClock, now: Instant): Now {
            val also = data.alongside(now, clock)?.let { " · $it" }.orEmpty()
            data.session?.let { s ->
                val rest = s.restEndsAt?.takeIf { it > now && it < s.endDate }
                val end = s.endDate.atZone(clock.zone).let { hhmm(it.hour * 60 + it.minute) }
                return when {
                    s.breakEndsAt?.let { it > now } == true -> Now(Mode.PAUSED, s.title, "Pausa até ${s.breakEndsAt!!.atZone(clock.zone).let { hhmm(it.hour * 60 + it.minute) }}", s.category, s.blockID, null, s.startedAt)
                    s.isPaused -> Now(Mode.PAUSED, s.title, "Pausado, faltam ${clockText(s.remaining(now))}", s.category, s.blockID, null, s.startedAt)
                    s.isOver(now) -> Now(Mode.OVER, s.title, "Tempo concluído", s.category, s.blockID, null, s.startedAt)
                    rest != null -> Now(Mode.RUNNING, "${s.title}: descanso", "Timer até $end", s.category, s.blockID, rest, s.startedAt)
                    else -> Now(Mode.RUNNING, s.title, data.stepLine(now, clock) ?: "Até $end$also", s.category, s.blockID, s.endDate, s.startedAt)
                }
            }
            data.currentBlock(now, clock)?.let {
                return Now(Mode.CURRENT, it.title, "${if (also.isEmpty()) "Agora, até" else "Até"} ${hhmm((it.startMinute + it.durationMinutes) % 1440)}$also", it.category, it.id)
            }
            data.nextBlock(now, clock)?.let { return Now(Mode.NEXT, it.title, "${if (also.isEmpty()) "Próximo, às" else "Às"} ${hhmm(it.startMinute)}$also", it.category, it.id) }
            return Now(Mode.FREE, if (data.log(clock.key(now)).off) "Dia de folga" else "Tudo em dia", "Nada mais na rotina de hoje")
        }
    }
}
