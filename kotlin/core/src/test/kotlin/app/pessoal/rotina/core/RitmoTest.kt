package app.pessoal.rotina.core

import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals

/** Mesmos casos de RhythmTests.swift. */
class RitmoTest {
    private val clock = DayClock(ZoneId.of("America/Sao_Paulo"))
    private val today = "2026-12-28"

    @Test fun `o que aconteceu nas últimas semanas`() {
        val gym = RoutineBlock(title = "Treino", category = Category.TREINO, startMinute = 1080, durationMinutes = 60)
        val study = RoutineBlock(title = "Estudo", category = Category.ESTUDO, startMinute = 1200, durationMinutes = 50)
        val new = RoutineBlock(title = "Yoga", category = Category.PESSOAL, startMinute = 420, durationMinutes = 30)
        var d = AppData(onboarded = true, blocks = listOf(gym, study, new))
        for (back in 0..9) {
            val key = clock.adding(-back, today)
            var log = DayLog(plannedIDs = listOf(gym.id, study.id) + if (back < 2) listOf(new.id) else emptyList(), waterGoalMl = 2000, off = back == 3)
            if (back in 1..4) log = log.copy(status = log.status + (gym.id to BlockStatus.DONE), sessions = listOf(SessionRecord("Treino", Category.TREINO, 40, clock.date(key, 1140 + back * 5))))
            if (back != 0) log = log.copy(status = log.status + (study.id to if (back == 5) BlockStatus.SKIPPED else BlockStatus.DONE))
            d = d.copy(days = d.days + (key to log))
        }
        val now = clock.date(today, 600)
        // Hoje ainda não acabou, a folga não conta e a yoga é nova demais.
        assertEquals(listOf("Treino 3/8 1150", "Estudo 7/8 null"), d.rhythm(now, clock).map { "${it.block.title} ${it.done}/${it.planned} ${it.usual}" })
        assertEquals(null, d.copy(blocks = d.blocks.map { if (it.id == gym.id) it.copy(startMinute = 1155) else it }).rhythm(now, clock).first().usual)
        assertEquals(listOf(160, 0), listOf(d.focusMinutes(0, now, clock), d.focusMinutes(1, now, clock)))

        // Na segunda, o bom dia conta a semana que passou; antes de existir o domingo, não promete nada.
        for (back in 1..7) d = d.addWater(2000, clock.date(clock.adding(-back, today), 720), clock)
        fun morning(at: java.time.Instant, day: DayKey) = ReminderPlanner.plan(d, clock, at).firstOrNull { it.kind == PlannedNotification.Kind.MORNING && it.day == day }?.body
        val monday = "3 blocos. Primeiro: Yoga, 07:00. Na semana passada: 3 dias bons e 2 h 40 min de foco."
        assertEquals(monday, morning(clock.date(today, 300), today))
        assertEquals(monday, morning(clock.date(clock.adding(-1, today), 1300), today))
        d = d.setGoal(160, Category.TREINO).setGoal(60, Category.ESTUDO)
        assertEquals("$monday Objetivo batido: Treino.", morning(clock.date(today, 300), today), "só conta o que deu certo")
        val next = clock.adding(7, today)
        assertEquals(false, morning(clock.date(clock.adding(-1, next), 300), next).orEmpty().contains("semana"))
    }
}
