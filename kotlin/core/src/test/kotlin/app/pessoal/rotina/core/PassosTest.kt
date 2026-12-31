package app.pessoal.rotina.core

import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Mesmos casos de StepsTests.swift. */
class PassosTest {
    private val clock = DayClock(ZoneId.of("America/Sao_Paulo"))
    private val day = "2026-12-28"
    private fun at(minute: Int, second: Int = 0) = clock.date(day, 7 * 60 + minute).plusSeconds(second.toLong())
    private val block = RoutineBlock(title = "Manhã", category = Category.TREINO, startMinute = 420, durationMinutes = 15,
        steps = listOf("Alongar 5 min", "Banho 10 min", "Arrumar a mochila", "Café 90 s"))
    private val started = AppData(onboarded = true, blocks = listOf(block), settings = Settings(waterReminders = false, dailySummaries = false)).startSession(block, at(0), clock)
    private fun AppData.step(minute: Int, second: Int = 0) = stepClock(at(minute, second), clock)?.let { "${it.text} ${it.remaining?.toInt()}" }

    @Test fun `tempo no texto do passo`() {
        val cases = mapOf("Alongar 5 min" to 300, "Prancha 30s" to 30, "10 minutos de leitura" to 600, "Yoga 1h" to 3600, "Pausa 45 seg" to 45,
            "Supino 4x10" to null, "Prancha 3x30s" to null, "Prancha 3 x 30 s" to null, "Correr 5 km" to null, "Ver 2 séries" to null, "Bater 0 min" to null, "Descanso 1,5 min" to null, "Sentar 20 MIN" to 1200,
            "Ligar às 18h" to null, "Ligar às 2h" to null, "Remédio 8h" to null, "Caminhada de 1h" to 3600, "Caminhar 1h30" to 5400, "Caminhar 1h30min" to 5400,
            "Yoga 1 h e 15 min" to 4500, "Prancha 1 min 30 s" to 90, "Prancha 1min30" to 90, "Ler 30 min 2 capítulos" to 1800)
        for ((text, seconds) in cases) assertEquals(seconds, stepSeconds(text), text)
    }

    @Test fun `um passo de cada vez`() {
        assertEquals(990.0, started.session!!.plannedSeconds, "a soma dos passos passa do bloco")
        assertEquals("Alongar 5 min 300", started.step(0))
        assertEquals("Alongar 5 min 60", started.step(4))
        assertEquals("Alongar 5 min, até 07:05", started.stepLine(at(4), clock))
        assertEquals("Arrumar a mochila, até 07:16", started.advanceSteps(at(15, 20), clock).stepLine(at(15, 20), clock))
        // Terminou antes: o banho começa na hora do toque.
        val early = started.tapStep(0, at(4), clock)
        assertEquals("Banho 10 min 600", early.step(4))
        assertEquals("Banho 10 min 0", early.step(14))
        // Sem tocar em nada, os dois acabam sozinhos e o sem tempo espera.
        val alone = started.advanceSteps(at(15, 20), clock)
        assertEquals(setOf(0, 1), alone.log(day).stepsDone[block.id])
        assertEquals("Arrumar a mochila null", alone.step(15, 20))
        assertEquals(alone, alone.advanceSteps(at(16), clock))
        assertEquals("Café 90 s 90", alone.tapStep(2, at(16), clock).step(16))
        // A pausa segura o passo.
        val paused = started.togglePause(at(2))
        assertEquals("Alongar 5 min 180", paused.advanceSteps(at(9), clock).step(9))
        assertEquals("Alongar 5 min 180", paused.togglePause(at(9)).step(9))
        assertNull(started.endSession(true, at(10), clock).step(10))
    }

    @Test fun `avisa quando muda de passo`() {
        fun plan(d: AppData, minute: Int) = ReminderPlanner.plan(d, clock, at(minute)).filter { it.kind == PlannedNotification.Kind.STEP_END }.map { "${it.title} ${it.date.since(at(0)).toInt()}" }
        assertEquals(listOf("Banho 10 min 300", "Arrumar a mochila 900"), plan(started, 0))
        assertEquals(listOf("Arrumar a mochila 840"), plan(started.tapStep(0, at(4), clock), 4))
        assertEquals(emptyList(), plan(started.togglePause(at(1)), 1))
    }
}
