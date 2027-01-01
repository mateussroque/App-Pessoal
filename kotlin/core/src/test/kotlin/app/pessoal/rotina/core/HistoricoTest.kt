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

    @Test fun `nota do dia`() {
        val next = clock.adding(1, day)
        assertTrue(AppData().setNote("  ", day).days.isEmpty(), "sem texto, nada a guardar")
        val d = AppData().setNote(" Rendeu bem.\n", day).setNote("Cansado", next)
        assertEquals("Rendeu bem.", d.log(day).note)
        assertEquals(null, d.score(day), "nota não é registro da rotina")
        assertEquals(listOf(next, day), d.notes(clock.adding(2, day)))
        assertEquals(listOf(day), d.notes(next))
        assertEquals("Rendeu bem.", appDataFromJson(d.toJson()).log(day).note)
        // Cada aparelho escreveu em um dia; depois um deles apaga.
        fun SyncFile.write(text: String, key: DayKey, hour: Int) = data.setNote(text, key).let { copy(data = it, marks = mark(data, it, marks, device, clock.date(day, hour * 60))) }
        var phone = SyncFile("FONE", "", AppData()).write("Rendeu bem.", day, 20)
        var pc = SyncFile("PC", "", AppData()).write("Cansado", next, 21)
        phone = merge(phone, pc); pc = merge(pc, phone)
        assertEquals("Rendeu bem.", pc.data.log(day).note)
        assertEquals("Cansado", phone.data.log(next).note)
        pc = pc.write("", day, 22)
        assertEquals("", merge(phone, pc).data.log(day).note)
    }
}
