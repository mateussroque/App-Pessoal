package app.pessoal.rotina.core

import java.time.ZoneId
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals

/** Mesmos casos de RepeatTests.swift. */
class RepeteTest {
    private val clock = DayClock(ZoneId.of("America/Sao_Paulo"))
    private fun task(due: DayKey, repeats: TaskRepeat) = WorkTask(UUID.fromString("00000000-0000-4000-8000-0000000000FF"), "Pagar", dueDay = due, dueMinute = 540, repeats = repeats, createdAt = clock.date("2026-01-01", 600))
    private fun next(due: DayKey, today: DayKey, repeats: TaskRepeat) = task(due, repeats).next(today, clock, clock.date(today, 600))?.dueDay

    @Test fun `quando volta`() {
        assertEquals("2026-12-29", next("2026-12-28", "2026-12-28", TaskRepeat.DAILY))
        assertEquals("2026-12-29", next("2026-12-20", "2026-12-28", TaskRepeat.DAILY)) // atrasada: uma só
        assertEquals("2027-01-04", next("2027-01-01", "2026-12-31", TaskRepeat.WORKDAYS))
        assertEquals("2027-01-07", next("2026-12-31", "2026-12-28", TaskRepeat(setOf(5)))) // feita antes da hora
        assertEquals("2027-01-05", next("2026-12-05", "2026-12-28", TaskRepeat.MONTHLY))
        assertEquals("2027-12-28", next("2026-12-28", "2026-12-28", TaskRepeat.YEARLY))
        // Dia 31: fevereiro tem 28 e março volta ao 31.
        var t = task("2027-01-31", TaskRepeat.MONTHLY)
        val days = List(3) { t = t.next(t.dueDay!!, clock, t.createdAt)!!; t.dueDay }
        assertEquals(listOf<String?>("2027-02-28", "2027-03-31", "2027-04-30"), days)
        assertEquals("2027-03-28", next("2027-02-28", "2027-02-28", TaskRepeat.MONTHLY))
    }

    @Test fun `concluir cria a próxima e desfazer tira`() {
        val now = clock.date("2026-12-28", 600)
        val t = task("2026-12-28", TaskRepeat.DAILY)
        val done = AppData(tasks = listOf(t)).setTask(t.id, true, now, clock)
        assertEquals(listOf<String?>("2026-12-28", "2026-12-29"), done.tasks.map { it.dueDay })
        assertEquals("00000000-0000-4000-8000-000000000100", done.tasks[1].id.toString())
        assertEquals(done, done.setTask(t.id, true, now, clock))
        assertEquals(listOf(t), done.setTask(t.id, false, now, clock).tasks)
        // As concluídas antigas saem, para a lista não crescer para sempre.
        val later = clock.date("2027-03-10", 600)
        assertEquals(2, done.setTask(done.tasks[1].id, true, later, clock).tasks.size)
        assertEquals(TaskRepeat(setOf(4)), t.copy(repeats = TaskRepeat(setOf(2))).dated("2026-12-30", clock).repeats)
    }
}
