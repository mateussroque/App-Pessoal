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

    @Test fun `objetivo da semana`() {
        // 2026-12-28 é segunda.
        fun AppData.study(offset: Int, minutes: Int) = clock.adding(offset, day).let { key ->
            copy(days = days + (key to log(key).let { it.copy(sessions = it.sessions + SessionRecord("Estudo", Category.ESTUDO, minutes, clock.date(key, 600))) }))
        }
        var d = AppData().study(-1, 100).study(0, 30).study(2, 45).study(2, 15)
        assertEquals(listOf(100, 30, 90, 90, 0), listOf(-1, 0, 2, 6, 7).map { d.weekMinutes(Category.ESTUDO, clock.date(clock.adding(it, day), 720), clock) }, "de segunda a domingo")
        d = d.setGoal(600, Category.ESTUDO)
        assertEquals(mapOf("estudo" to 600), appDataFromJson(d.toJson()).goals)
        fun SyncFile.change(new: AppData, hour: Int) = copy(data = new, marks = mark(data, new, marks, device, clock.date(day, hour * 60)))
        val phone = SyncFile("FONE", "", AppData()).change(d, 10)
        var pc = merge(SyncFile("PC", "", AppData()), phone)
        assertEquals(mapOf("estudo" to 600), pc.data.goals)
        pc = pc.change(pc.data.setGoal(0, Category.ESTUDO), 11)
        assertEquals(emptyMap(), merge(phone, pc).data.goals)
    }

    @Test fun `timer de uma tarefa`() {
        fun at(m: Int) = clock.date(day, 600 + m)
        val task = WorkTask(title = "Relatório", dueDay = day, repeats = TaskRepeat(setOf(2)), createdAt = at(0), note = "Pedir os números",
            items = listOf(TaskItem(text = " Gráficos "), TaskItem(text = " "))).also { assertEquals("0 de 2", it.itemsText) }.tidy
        assertEquals(listOf("Gráficos"), task.items?.map { it.text }, "item em branco não fica")
        var d = AppData(onboarded = true, tasks = listOf(task)).startSession(task, Category.TRABALHO, 25, at(0), clock)
        assertEquals(task.id, d.session?.taskID)
        assertEquals(d, appDataFromJson(d.toJson()))
        d = d.endSession(true, at(25), clock)
        assertEquals(listOf("Relatório 25"), d.log(day).sessions.map { "${it.title} ${it.minutes}" })
        assertEquals(null, d.tasks[0].doneAt, "pode faltar mais uma rodada")
        d = d.setItem(task.items!![0].id, task.id, true)
        assertEquals("1 de 1", d.tasks[0].itemsText)
        assertEquals(null, d.tasks[0].doneAt, "marcar os itens não conclui a tarefa")
        d = d.setTask(task.id, true, at(30), clock)
        assertEquals(listOf("Pedir os números", "Pedir os números"), d.tasks.map { it.note }, "a próxima vez leva as anotações")
        assertEquals(listOf("1 de 1", "0 de 1"), d.tasks.map { it.itemsText }, "a próxima vez começa do zero")
    }

    @Test fun `feriado sem trabalho`() {
        assertEquals(listOf("Carnaval", "Carnaval", "Sexta-feira Santa", "Corpus Christi", "Carnaval", "Sexta-feira Santa", "Corpus Christi", "Natal", null),
            listOf("2026-02-16", "2026-02-17", "2026-04-03", "2026-06-04", "2027-02-09", "2027-03-26", "2027-05-27", "2026-12-25", "2026-12-24").map(::holiday))
        val all = (1..7).toSet()
        val work = RoutineBlock(title = "Trabalho", category = Category.TRABALHO, startMinute = 540, durationMinutes = 480, weekdays = all)
        val gym = RoutineBlock(title = "Treino", category = Category.TREINO, startMinute = 1100, durationMinutes = 60, weekdays = all)
        val eve = "2026-12-24"; val xmas = "2026-12-25"
        val before = AppData(onboarded = true, blocks = listOf(work, gym))
        fun AppData.said(kind: PlannedNotification.Kind, day: DayKey) = ReminderPlanner.plan(this, clock, clock.date(eve, 300)).firstOrNull { it.kind == kind && it.day == day }?.body
        assertEquals(null, before.holidayOffer(eve, clock))
        assertEquals(HolidayOffer("Natal", listOf(work.id), false), before.holidayOffer(xmas, clock))
        assertEquals("Ainda em aberto: 2 blocos. Amanhã é feriado: Natal. Amanhã começa às 09:00: Trabalho.", before.said(PlannedNotification.Kind.EVENING, eve))
        assertEquals("Amanhã é feriado: Natal. Amanhã começa às 09:00: Trabalho.",
            before.setStatus(work.id, BlockStatus.DONE, eve).setStatus(gym.id, BlockStatus.DONE, eve).said(PlannedNotification.Kind.EVENING, eve), "com tudo feito, o feriado ainda é avisado")
        val d = before.setRemoved(listOf(work.id), true, xmas)
        // Lembrete pedido antes de tirar o trabalho não toca, e mudar só a sexta não o traz de volta.
        val morning = clock.date(xmas, 535)
        assertEquals(emptyList(), ReminderPlanner.plan(d.snooze(work.id, 10, xmas, morning), clock, morning).filter { it.target == work.id && it.day == xmas })
        assertEquals(listOf("Treino"), d.saveBlock(work.copy(durationMinutes = 500), 6, morning, clock).blocksOn(xmas, clock).map { it.title })
        assertEquals(listOf("Treino"), d.blocksOn(xmas, clock).map { it.title })
        assertEquals(2, d.blocksOn(eve, clock).size, "a rotina da semana não muda")
        assertEquals(true, d.holidayOffer(xmas, clock)?.removed)
        assertEquals("1 bloco. Primeiro: Treino, 18:20. Hoje é feriado: Natal.", d.said(PlannedNotification.Kind.MORNING, xmas))
        assertEquals(d, appDataFromJson(d.toJson()))
        val pc = SyncFile("PC", "", before)
        val phone = SyncFile("FONE", "", d, mark(before, d, emptyMap(), "FONE", clock.date(eve, 1200)))
        assertEquals(setOf(work.id), merge(pc, phone).data.log(xmas).removed)
        assertEquals(2, d.setRemoved(listOf(work.id), false, xmas).blocksOn(xmas, clock).size)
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
