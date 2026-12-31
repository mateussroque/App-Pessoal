package app.pessoal.rotina.core

import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals

/** Mesmos casos de AdjustTests.swift. */
class AjusteTest {
    private val clock = DayClock(ZoneId.of("America/Sao_Paulo"))
    private val day = "2026-12-28"
    private fun at(hhmm: Int) = clock.date(day, hhmm / 100 * 60 + hhmm % 100)
    private fun block(title: String, start: Int, minutes: Int, c: Category = Category.ESTUDO) =
        RoutineBlock(title = title, category = c, startMinute = start / 100 * 60 + start % 100, durationMinutes = minutes)
    private val work = block("Trabalho", 900, 540, Category.TRABALHO)
    private val lunch = block("Almoço", 1200, 60, Category.REFEICAO)
    private val call = block("Reunião", 1000, 30, Category.TRABALHO)
    private val gym = block("Treino", 1815, 60, Category.TREINO)
    private val music = block("Música", 1815, 60)
    private val dinner = block("Jantar", 1930, 40, Category.REFEICAO)
    private val study = block("Estudo", 2100, 50)
    private val data = AppData(onboarded = true, blocks = listOf(work, lunch, call, gym, music, dinner, study))

    @Test fun `empurra só o necessário`() {
        // O treino uma hora mais tarde: a música vai junto, o jantar anda 45 min e o intervalo antes do estudo absorve o resto.
        assertEquals("Música às 19:15\nJantar às 20:15", data.pushed(gym.id, 19 * 60 + 15, day, clock).text)
        assertEquals("", data.pushed(lunch.id, 13 * 60, day, clock).text, "o expediente fica no lugar")
        assertEquals("", data.pushed(gym.id, 18 * 60, day, clock).text, "mais cedo não empurra ninguém")
        val done = data.setStatus(dinner.id, BlockStatus.DONE, day)
        assertEquals("Música às 19:15", done.pushed(gym.id, 19 * 60 + 15, day, clock).text)
        val late = data.pushed(gym.id, 23 * 60, day, clock)
        assertEquals("Música às 23:00\nJantar às 00:00\nEstudo às 00:40", late.text)
        assertEquals(0, data.move(late, day).log(day).moves[dinner.id])
    }

    @Test fun `acha o horário livre`() {
        assertEquals(20 * 60 + 10, data.freeMinute(50, 18 * 60, day, clock))
        assertEquals(18 * 60, data.freeMinute(15, 17 * 60, day, clock))
        assertEquals(21 * 60 + 50, data.freeMinute(30, 20 * 60, day, clock, busy = listOf(20 * 60..20 * 60 + 40)))
        assertEquals(null, data.freeMinute(120, 18 * 60, day, clock))
    }

    @Test fun `compromisso que atravessa a noite só ocupa a parte de hoje`() {
        val tomorrow = clock.adding(1, day)
        assertEquals(240..720, clock.busy(clock.date(clock.adding(-1, day), 22 * 60), clock.date(day, 12 * 60), day))
        assertEquals(22 * 60..28 * 60, clock.busy(clock.date(day, 22 * 60), clock.date(tomorrow, 12 * 60), day))
        assertEquals(60..120, clock.busy(clock.date(day, 60), clock.date(day, 120), day)) // 01:00 da madrugada ainda é hoje
        assertEquals(null, clock.busy(clock.date(tomorrow, 600), clock.date(tomorrow, 660), day))
        // 03:57: não sobra dia, e o horário não pode dar a volta para a manhã que já passou.
        assertEquals(null, data.copy(settings = data.settings.copy(sleepMinute = 239)).freeMinute(30, 1677 + 5, day, clock))
    }

    @Test fun `encaixa o que ficou em aberto`() {
        // Às 19:20, treino e música passaram. A reunião era dentro do expediente, que também acabou.
        assertEquals("Reunião às 20:10\nTreino às 21:50".lines().first(), data.fitMissed(at(1920), clock).text.lines().first())
        // Às 13:10 a reunião perdida cabe dentro do expediente, e o almoço perdido não volta.
        assertEquals("Reunião às 13:15", data.fitMissed(at(1310), clock).text)
        val moved = data.move(data.fitMissed(at(1310), clock), day)
        assertEquals(emptyList(), moved.fitMissed(at(1311), clock))
        val two = AppData(onboarded = true, blocks = listOf(block("A", 800, 60), block("B", 900, 60), block("C", 1500, 60)))
        assertEquals("A às 13:05\nB às 16:00", two.fitMissed(at(1300), clock).text)
    }
}
