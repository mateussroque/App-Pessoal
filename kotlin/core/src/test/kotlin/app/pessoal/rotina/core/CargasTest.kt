package app.pessoal.rotina.core

import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals

/** Mesmos casos de LoadsTests.swift. */
class CargasTest {
    private val clock = DayClock(ZoneId.of("America/Sao_Paulo"))
    private val day = "2026-12-28"

    @Test fun `nome do exercício`() {
        val cases = mapOf("Supino reto 4x10" to "supino reto", "Remada - 3 x 12" to "remada", "Agachamento: 5×5" to "agachamento", "Aquecer 5 min" to null, "4x10" to null, "Leg press 45 4x12" to "leg press 45",
            "Supino (barra) 4x10" to "supino (barra)", "4x10 Supino" to "supino")
        for ((step, name) in cases) assertEquals(name, exerciseName(step), step)
        assertEquals("40 kg, 42,5 kg", "${kgText(40_000)}, ${kgText(42_500)}")
    }

    @Test fun `última carga e progresso`() {
        val before = clock.adding(-7, day)
        val d = AppData().setLoad("supino", 40_000, before).setLoad("supino", 42_500, clock.adding(-2, day)).setLoad("remada: baixa", 30_000, before)
        assertEquals(42_500, d.lastLoad("supino", day))
        assertEquals(40_000, d.lastLoad("supino", clock.adding(-3, day)))
        assertEquals(null, d.lastLoad("supino", clock.adding(-8, day)))
        val today = d.setLoad("supino", 45_000, day)
        assertEquals("Remada: baixa 30 kg 30 kg, Supino 40 kg 45 kg", today.loadProgress(clock.date(day, 600), clock).joinToString { "${it.name} ${kgText(it.first)} ${kgText(it.last)}" })
        assertEquals(42_500, today.setLoad("supino", 0, day).lastLoad("supino", day))
        // Vai para os outros aparelhos, mesmo com dois-pontos no nome.
        val mine = SyncFile("A", "A", today, markAll(today, "A", clock.date(day, 600)))
        assertEquals(today.days, join(SyncFile("B", "B", AppData()), mine, keep = false, now = clock.date(day, 601)).data.days)
        assertEquals(today, appDataFromJson(today.toJson()))
    }
}
