package app.pessoal.rotina.core

import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Mesmos casos de HistoryTests.swift. */
class HistoricoTest {
    private val clock = DayClock(ZoneId.of("America/Sao_Paulo"))
    private val day = "2026-12-28"

    @Test fun `corrigir um dia que passou`() {
        val study = RoutineBlock(title = "Estudo", category = Category.ESTUDO, startMinute = 600, durationMinutes = 60)
        val run = RoutineBlock(title = "Corrida", category = Category.TREINO, startMinute = 420, durationMinutes = 30, isActive = false)
        val later = RoutineBlock(title = "Novo", category = Category.ESTUDO, startMinute = 500, durationMinutes = 30)
        var d = AppData(onboarded = true, blocks = listOf(study, run, later), days = mapOf(day to DayLog(plannedIDs = listOf(run.id, study.id), waterGoalMl = 500, moves = mapOf(run.id to 660))))
        assertEquals(listOf("Estudo 600", "Corrida 660"), d.pastBlocks(day).map { "${it.title} ${it.startMinute}" }, "apagado da rotina continua no dia; criado depois, não")
        assertEquals(0.0, d.score(day))
        d = d.setStatus(study.id, BlockStatus.DONE, day).setStatus(run.id, BlockStatus.DONE, day).addForgottenWater(250, day, clock).addForgottenWater(250, day, clock)
        assertEquals(1.0, d.score(day))
        assertTrue(d.log(day).water.all { clock.key(it.at) == day })
        assertEquals(listOf(1L, 2L).map { clock.date(day, 720).plusSeconds(it) }, d.log(day).water.map { it.at }, "a mesma hora no iPhone e no Kotlin: é a chave da sincronização")
        assertEquals(1, d.streak(clock.date(clock.adding(1, day), 600), clock))
        assertEquals(250, d.removeWater(day).log(day).waterMl)
        d = d.setStatus(run.id, null, day).deleteBlock(run.id)
        assertEquals(listOf("Estudo", "Bloco apagado"), d.pastBlocks(day).map { it.title }, "ainda conta no dia, então ainda dá para marcar")
        assertEquals(1.0, d.setStatus(run.id, BlockStatus.DONE, day).score(day))
    }
}
