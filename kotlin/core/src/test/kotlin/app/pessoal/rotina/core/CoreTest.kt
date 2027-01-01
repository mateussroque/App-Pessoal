package app.pessoal.rotina.core

import app.pessoal.rotina.core.PlannedNotification.Kind
import java.time.Instant
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Os mesmos casos de Core/Tests/RotinaCoreTests/CoreTests.swift, para as duas versões não se afastarem. */
class CoreTest {
    private val clock = DayClock(ZoneId.of("America/Sao_Paulo"))
    private val day = "2026-12-28" // segunda-feira
    private val tomorrow = "2026-12-29"

    private fun at(h: Int, m: Int = 0): Instant = clock.date(day, h * 60 + m)
    private fun Instant.days(n: Int) = plusSeconds(n * 86_400L)

    private val base = AppData(onboarded = true,
        settings = Settings(dailySummaries = false, waterReminders = false, followUps = false))

    private fun block(title: String, category: Category, start: Int, minutes: Int, lead: Int? = 5, days: Set<Int> = (1..7).toSet()) =
        RoutineBlock(title = title, category = category, startMinute = start, durationMinutes = minutes, reminderLead = lead, weekdays = days)

    private fun plan(d: AppData, now: Instant) = ReminderPlanner.plan(d, clock, now)

    // region Dia lógico

    @Test fun `o dia vira as quatro`() {
        assertEquals(day, clock.key(at(23, 59)))
        assertEquals(day, clock.key(at(2)), "02:00 ainda pertence ao dia anterior")
        assertEquals(tomorrow, clock.key(at(2).plusSeconds(7200)))
        assertTrue(at(0, 30) > at(23))
        assertEquals(2, clock.weekday(day))
        assertEquals(1, clock.weekday("2026-12-27"))
        assertEquals("2027-01-01", clock.adding(4, day))
    }

    @Test fun `bloco de madrugada fica no fim`() {
        val d = base.copy(blocks = listOf(block("Leitura", Category.PESSOAL, 30, 20), block("Jantar", Category.REFEICAO, 1200, 30)))
        assertEquals(listOf("Jantar", "Leitura"), d.blocksOn(day, clock).map { it.title })
    }

    // endregion
    // region Blocos

    @Test fun `atual e proximo`() {
        val a = block("A", Category.ESTUDO, 600, 60)
        val d = base.copy(blocks = listOf(block("B", Category.TREINO, 720, 60), a, block("C", Category.TREINO, 610, 60, days = setOf(7))))
        assertEquals("A", d.currentBlock(at(10, 30), clock)?.title)
        assertEquals("B", d.nextBlock(at(10, 30), clock)?.title)
        assertNull(d.currentBlock(at(11), clock))
        assertNull(d.setStatus(a.id, BlockStatus.DONE, day).currentBlock(at(10, 30), clock))
    }

    @Test fun `duas coisas ao mesmo tempo`() {
        val coffee = block("Café da manhã", Category.REFEICAO, 540, 30)
        val work = block("Trabalho", Category.TRABALHO, 540, 50)
        val d = base.copy(blocks = listOf(work, coffee))
        assertEquals("com Café da manhã", d.alongside(at(8), clock))
        assertEquals("Café da manhã", d.currentBlock(at(9, 10), clock)?.title, "o mais curto fica em destaque")
        assertEquals("com Trabalho", d.alongside(at(9, 10), clock))
        assertNull(d.alongside(at(9, 40), clock), "o café já acabou")
        val running = d.copy(session = ActiveSession(work.id, "Trabalho", Category.TRABALHO, at(9, 5), 3000.0))
        assertEquals("com Café da manhã", running.alongside(at(9, 10), clock))
        assertNull(running.setStatus(coffee.id, BlockStatus.DONE, day).alongside(at(9, 10), clock))
    }

    @Test fun `litros em portugues`() =
        assertEquals(listOf("250 ml", "1 L", "1,5 L", "1,75 L", "2 L", "10 L"), listOf(250, 1000, 1500, 1750, 2000, 10000).map(::litros))

    @Test fun `bloco criado tarde comeca na proxima vez`() {
        val d = base.copy(blocks = starterBlocks(390, 1350, setOf(Category.REFEICAO), at(17)))
        assertEquals(listOf("Jantar"), d.blocksOn(day, clock).map { it.title })
        assertEquals(4, d.blocksOn(tomorrow, clock).size)
    }

    // endregion
    // region Sessão

    @Test fun `pausar estender e concluir`() {
        val b = block("Estudo", Category.ESTUDO, 600, 50)
        var d = base.copy(blocks = listOf(b)).startSession(b, at(10), clock).togglePause(at(10, 10))
        assertEquals(40 * 60.0, d.session!!.remaining(at(10, 30)))
        d = d.togglePause(at(10, 30))
        assertEquals(at(11, 10), d.session!!.endDate)
        assertTrue(d.session.isOver(at(12)))
        d = d.extendSession(5, at(12))
        assertEquals(at(12, 5), d.session!!.endDate, "continuar depois do fim conta a partir de agora")
        d = d.endSession(true, at(15), clock)
        assertNull(d.session)
        assertEquals(55, d.log(day).sessions.first().minutes, "esquecer ligado não infla o tempo")
        assertEquals(BlockStatus.DONE, d.status(b.id, day))
    }

    @Test fun `nova sessao registra a anterior sem concluir`() {
        val b = block("Estudo", Category.ESTUDO, 600, 50)
        val d = base.copy(blocks = listOf(b)).startSession(b, at(10), clock)
            .startSession("Foco", Category.TRABALHO, 25, at(10, 20), clock)
        assertEquals(20, d.log(day).sessions.first().minutes)
        assertNull(d.status(b.id, day))
        assertEquals("Foco", d.session?.title)
    }

    @Test fun `sessao curta nao e registrada`() {
        val d = base.startSession("Foco", Category.TRABALHO, 25, at(10), clock).endSession(false, at(10).plusSeconds(30), clock)
        assertTrue(d.log(day).sessions.isEmpty())
    }

    @Test fun `timer que acabou conta quando comeca outro`() {
        val a = block("Treino", Category.TREINO, 1080, 60)
        val b = block("Estudo", Category.ESTUDO, 1230, 50)
        val d = base.copy(blocks = listOf(a, b)).startSession(a, at(18), clock).startSession(b, at(19, 30), clock)
        assertEquals(BlockStatus.DONE, d.status(a.id, day))
    }

    @Test fun `sessao esquecida se fecha`() {
        val a = block("Estudo", Category.ESTUDO, 1200, 60)
        val running = base.copy(blocks = listOf(a)).startSession(a, at(20), clock)
        assertNotNull(running.closeForgottenSession(at(21, 30), clock).session, "logo após o fim ainda dá para continuar")
        val closed = running.closeForgottenSession(at(22, 1), clock)
        assertNull(closed.session)
        assertEquals(BlockStatus.DONE, closed.status(a.id, day))

        val paused = running.togglePause(at(20, 10))
        assertNotNull(paused.closeForgottenSession(at(23), clock).session)
        val d = paused.closeForgottenSession(at(20).plusSeconds(43_200), clock)
        assertNull(d.session)
        assertNull(d.status(a.id, day), "pausado não vale como feito")
        assertEquals(listOf(10), d.log(day).sessions.map { it.minutes })
    }

    @Test fun `descanso perto do fim estende`() {
        var d = base.startSession("Treino", Category.TREINO, 60, at(18), clock).startRest(90, at(18, 30))
        assertEquals(at(19), d.session!!.endDate)
        d = d.startRest(90, at(18, 59))
        assertEquals(at(19, 5), d.session!!.endDate)
        d = d.startRest(60, at(19, 20))
        assertEquals(at(19, 25), d.session!!.endDate)
        assertEquals(at(19, 21), d.session.restEndsAt)
    }

    @Test fun `pausa entre rodadas de foco`() {
        var d = base.startSession("Inglês", Category.ESTUDO, 25, at(10), clock)
        assertEquals(d, d.startBreak(at(10, 20)), "só depois que a rodada acaba")
        d = d.startBreak(at(10, 27))
        assertEquals(at(10, 32), d.session?.breakEndsAt)
        assertEquals(25 * 60.0, d.session!!.remaining(at(10, 30)))
        val n = plan(d, at(10, 28)).first { it.kind == Kind.PAUSED }
        assertEquals(at(10, 32) to "Mais 25 min de Inglês?", n.date to n.body)
        d = d.togglePause(at(10, 32))
        assertNull(d.session!!.restEndsAt)
        assertEquals(at(10, 57), d.session.endDate)
        d = d.startBreak(at(10, 57))
        assertEquals(25 * 60.0, d.session!!.remaining(at(11)), "a rodada não cresce")
        assertEquals(listOf(50), d.endSession(true, at(11), clock).log(day).sessions.map { it.minutes }, "a pausa não conta como foco")

        // Largado no meio da segunda rodada: a primeira já cumpriu o bloco.
        val work = block("Trabalho", Category.TRABALHO, 780, 50)
        val dropped = base.copy(blocks = listOf(work)).startSession(work, at(13), clock).startBreak(at(13, 50)).togglePause(at(13, 55)).startSession("Inglês", Category.ESTUDO, 25, at(14), clock)
        assertEquals(BlockStatus.DONE, dropped.status(work.id, day))

        // Esquecido na pausa: a rodada inteira já vale.
        val b = block("Inglês", Category.ESTUDO, 720, 30)
        d = d.copy(blocks = listOf(b)).startSession(b, at(12), clock)
        d = d.startBreak(d.session!!.endDate).closeForgottenSession(at(12).plusSeconds(86400), clock)
        assertEquals(BlockStatus.DONE, d.status(b.id, day))
    }

    // endregion
    // region Progresso

    @Test fun `historico nao muda com a rotina`() {
        val a = block("A", Category.REFEICAO, 600, 30)
        val b = block("B", Category.REFEICAO, 700, 30)
        val d = base.copy(blocks = listOf(a, b)).refreshPlan(at(9), clock)
            .setStatus(a.id, BlockStatus.DONE, day).setStatus(b.id, BlockStatus.OFF_PLAN, day).addWater(1000, at(9), clock)
        assertEquals((1 + 0.5 + 0.5) / 3, d.score(day)!!, 0.001)
        assertEquals(2.0 / 3, d.copy(blocks = emptyList()).refreshPlan(at(9).days(1), clock).score(day)!!, 0.001)
    }

    @Test fun `sequencia ignora hoje incompleto`() {
        var d = base
        for (i in 0..3) {
            val t = at(9).days(-i)
            d = d.refreshPlan(t, clock)
            if (i == 1 || i == 2) d = d.addWater(2000, t, clock)
        }
        assertEquals(2, d.streak(at(9), clock))
        assertEquals(3, d.addWater(2000, at(10), clock).streak(at(11), clock))
    }

    // endregion
    // region Lembretes

    @Test fun `feito ou em andamento nao toca`() {
        val a = block("A", Category.ESTUDO, 600, 60, lead = 10)
        var d = base.copy(blocks = listOf(a), settings = base.settings.copy(followUps = true))
        fun today(now: Instant) = plan(d, now).filter { it.day == day }
        assertEquals(listOf(at(9, 50), at(11)), today(at(9)).map { it.date })
        d = d.startSession(a, at(9, 30), clock)
        assertEquals(listOf(Kind.ROUND_END), today(at(9, 31)).map { it.kind })
        d = d.endSession(true, at(10), clock)
        assertTrue(today(at(10, 1)).isEmpty())
    }

    @Test fun `refeicao avisa uma vez so`() {
        val d = base.copy(settings = base.settings.copy(followUps = true), blocks = listOf(block("Almoço", Category.REFEICAO, 720, 30, lead = 0)))
        assertEquals(listOf(Kind.MEAL), plan(d, at(9)).filter { it.day == day }.map { it.kind })
    }

    @Test fun `sem lembrete fica em silencio`() =
        assertTrue(plan(base.copy(blocks = listOf(block("A", Category.ESTUDO, 720, 30, lead = null))), at(9)).isEmpty())

    @Test fun `adiar o aviso substitui o original`() {
        val a = block("Almoço", Category.REFEICAO, 720, 30, lead = 0)
        val n = plan(base.copy(blocks = listOf(a)).snooze(a.id, 10, day, at(12)), at(12, 1)).filter { it.day == day }
        assertEquals(listOf(at(12, 10)), n.map { it.date })
        assertEquals(Kind.MEAL, n.first().kind)
    }

    @Test fun `agua conta do ultimo copo e para na meta`() {
        val d = base.copy(settings = base.settings.copy(waterReminders = true)).addWater(250, at(10, 10), clock)
        fun water(d: AppData) = plan(d, at(10, 11)).filter { it.kind == Kind.WATER && it.day == day }
        assertEquals(at(11, 40), water(d).first().date)
        assertTrue(water(d).last().date <= at(21, 30))
        assertTrue(water(d.addWater(1750, at(10, 11), clock)).isEmpty())
    }

    @Test fun `agua cede a vez`() {
        val d = base.copy(settings = base.settings.copy(waterReminders = true), blocks = listOf(block("Café", Category.REFEICAO, 485, 30, lead = 0)))
        val water = plan(d, at(7)).filter { it.day == day && it.kind == Kind.WATER }.map { it.date }
        assertFalse(at(8) in water)
        assertTrue(at(9, 30) in water)
    }

    @Test fun `fila respeita o limite`() {
        val d = AppData(onboarded = true, blocks = starterBlocks(390, 1350, Category.builtIn.toSet()), settings = Settings(waterEveryMinutes = 30))
        val plan = plan(d, at(9))
        assertEquals(ReminderPlanner.LIMIT, plan.size)
        assertEquals(plan.size, plan.map { it.id }.toSet().size)
        assertTrue(plan.all { it.date > at(9) })
    }

    @Test fun `pausa esquecida avisa uma vez`() {
        var d = base.startSession("Foco", Category.ESTUDO, 25, at(10), clock).startRest(60, at(10, 1))
        assertEquals(listOf(Kind.REST_END, Kind.ROUND_END), plan(d, at(10, 1)).map { it.kind })
        d = d.togglePause(at(10, 5))
        val n = plan(d, at(10, 6))
        assertEquals(listOf(Kind.PAUSED), n.map { it.kind })
        assertEquals(at(10, 20), n.first().date)
        assertEquals(at(10), n.first().session)
    }

    @Test fun `a noite diz como o amanhã começa`() {
        fun body(d: AppData) = plan(d, at(9)).firstOrNull { it.kind == Kind.EVENING && it.day == day }?.body
        val d = AppData(onboarded = true, blocks = listOf(RoutineBlock(title = "Café", category = Category.REFEICAO, startMinute = 420, durationMinutes = 20)))
        assertEquals("Ainda em aberto: 1 bloco. Amanhã começa às 07:00: Café.", body(d))
        val off = d.copy(days = mapOf(clock.adding(1, day) to DayLog(off = true)))
        assertEquals("Ainda em aberto: 1 bloco. Amanhã é folga.", body(off))
        assertEquals(null, body(off.setStatus(d.blocks[0].id, BlockStatus.DONE, day)))
    }

    @Test fun `atrasadas passam para hoje`() {
        val yesterday = clock.adding(-1, day)
        val tomorrow = clock.adding(1, day)
        val before = AppData(tasks = listOf(WorkTask(title = "Atrasada", dueDay = yesterday, dueMinute = 600, createdAt = at(8)), WorkTask(title = "Feita", dueDay = yesterday, doneAt = at(8), createdAt = at(8)),
            WorkTask(title = "Amanhã", dueDay = tomorrow, dueMinute = 600, createdAt = at(8)), WorkTask(title = "Sem data", createdAt = at(8))))
        val d = before.bringForward(day)
        assertEquals(listOf(day, yesterday, tomorrow, null), d.tasks.map { it.dueDay })
        assertEquals(listOf(null, null, 600, null), d.tasks.map { it.dueMinute })

        val finished = d.tasks[0].copy(doneAt = at(9))
        val back = d.copy(tasks = listOf(finished) + d.tasks.drop(1)).restore(listOf(before.tasks[0]))
        assertEquals(before.tasks[0].copy(doneAt = at(9)), back.tasks[0], "concluir nesse meio-tempo continua valendo")
        val gone = back.tasks.last()
        assertEquals(back.tasks, back.copy(tasks = back.tasks.dropLast(1)).restore(listOf(gone)).restore(listOf(gone)).tasks, "a apagada volta uma vez só")

        val rent = WorkTask(title = "Aluguel", dueDay = yesterday, dueMinute = 480, createdAt = at(8), repeats = TaskRepeat(months = 1))
        assertEquals(listOf(rent), AppData(tasks = listOf(rent)).bringForward(day).tasks, "a repetida guarda o dia do mês e a hora")
    }

    @Test fun `a noite nao e barulhenta`() {
        val d = AppData(onboarded = true, blocks = starterBlocks(390, 1350, Category.builtIn.toSet()))
        assertEquals(listOf(Kind.BLOCK, Kind.EVENING), plan(d, at(21, 30)).filter { it.day == day }.map { it.kind })
        val focus = d.startSession("Foco", Category.ESTUDO, 180, at(9), clock)
        assertFalse(plan(focus, at(9)).any { it.kind == Kind.WATER && it.date < at(12) })
    }

    // endregion
    // region Quando o dia sai do plano

    @Test fun `adiar vale so hoje`() {
        val a = block("Treino", Category.TREINO, 1080, 60, lead = 15)
        var d = base.copy(blocks = listOf(a)).postpone(a.id, 30, day, at(9), clock)
        assertEquals(1110, d.blocksOn(day, clock)[0].startMinute, "ainda não começou: soma ao horário")
        d = d.postpone(a.id, 30, day, at(19, 2), clock)
        assertEquals(19 * 60 + 35, d.blocksOn(day, clock)[0].startMinute, "já passou: conta a partir de agora")
        assertEquals(at(19, 30), plan(d, at(19, 2)).first().date)
        assertEquals(1080, d.blocksOn(tomorrow, clock)[0].startMinute)
        assertEquals(1080, d.blocks[0].startMinute, "a rotina da semana não muda")
        d = d.postpone(a.id, 600, day, at(22), clock)
        assertEquals(235, d.blocksOn(day, clock)[0].startMinute, "não passa da virada do dia")
        assertTrue(d.move(a.id, 1080, day).log(day).moves.isEmpty())
    }

    @Test fun `folga silencia e mantem a sequencia`() {
        var d = base.copy(settings = base.settings.copy(waterReminders = true, dailySummaries = true),
            blocks = listOf(block("A", Category.REFEICAO, 1200, 30)))
        for (i in 2..3) {
            val t = at(9).days(-i)
            d = d.refreshPlan(t, clock).addWater(2000, t, clock).setStatus(d.blocks[0].id, BlockStatus.DONE, clock.key(t))
        }
        d = d.setOff(1, at(9).days(-1), clock).setOff(1, at(9), clock).refreshPlan(at(9), clock)
        assertTrue(d.blocksOn(day, clock).isEmpty())
        assertTrue(plan(d, at(9)).all { it.day != day })
        assertNull(d.score(day))
        assertEquals(2, d.streak(at(9), clock))
        assertEquals(1, d.setOff(0, at(10), clock).blocksOn(day, clock).size)
    }

    @Test fun `ferias com data marcada`() {
        val rest = base.copy(settings = base.settings.copy(dailySummaries = true), blocks = listOf(block("A", Category.REFEICAO, 1200, 30)))
        val d = rest.setOff(clock.adding(3, day), clock.adding(7, day), clock)
        assertEquals(clock.adding(3, day)..clock.adding(7, day), d.timeOff(day, clock))
        assertEquals(1, d.blocksOn(day, clock).size)
        assertEquals(clock.adding(5, day)..clock.adding(7, day), d.timeOff(clock.adding(5, day), clock), "no meio, só o que falta")
        val quick = d.setOff(1, at(9), clock)
        assertEquals(day..day, quick.timeOff(day, clock), "a folga de hoje não mexe nas férias")
        assertEquals(d.timeOff(day, clock), quick.setOff(0, at(9), clock).timeOff(day, clock))
        assertNull(d.setOff(0, at(9), clock).timeOff(day, clock))
        // Só a véspera da volta avisa.
        val inside = plan(d, at(9).days(4)).filter { it.kind == Kind.EVENING && it.day <= clock.adding(7, day) }
        assertEquals(listOf(clock.adding(7, day) to "Amanhã começa às 20:00: A."), inside.map { it.day to it.body })
    }

    @Test fun `editar so um dia da semana`() {
        val a = block("Almoço", Category.REFEICAO, 750, 45)
        var d = base.copy(blocks = listOf(a)).setStatus(a.id, BlockStatus.DONE, day)
            .saveBlock(a.copy(startMinute = 780), 2, at(14), clock)
        assertEquals(listOf(780), d.blocksOn(day, clock).map { it.startMinute })
        assertEquals(listOf(750), d.blocksOn(tomorrow, clock).map { it.startMinute })
        assertEquals(BlockStatus.DONE, d.status(d.blocksOn(day, clock)[0].id, day), "a marcação de hoje acompanha")
        d = d.deleteBlock(a.id, 3)
        assertTrue(d.blocksOn(tomorrow, clock).isEmpty())
        assertEquals(1, d.blocksOn("2026-12-30", clock).size)
    }

    // endregion
    // region Arquivo

    @Test fun `ida e volta do arquivo`() {
        val blocks = starterBlocks(390, 1350, setOf(Category.TREINO), at(8))
        val id = blocks[0].id
        val d = base.copy(blocks = blocks).setStatus(id, BlockStatus.DONE, day).toggleStep(id, 1, day).addWater(250, at(9), clock)
            .snooze(id, 10, day, at(9)).copy(session = ActiveSession(id, "Treino", Category.TREINO, at(9), 60.0))
            .addTask("Revisar", day, at(9)).setOff(2, at(9), clock).let { it.copy(days = it.days + (tomorrow to it.log(tomorrow).copy(moves = mapOf(id to 700)))) }
        assertEquals(d, appDataFromJson(d.toJson()))
    }

    @Test fun `backup antigo ganha os valores padrao`() {
        val d = appDataFromJson("""{"onboarded":true,"blocks":[],"settings":{"cupMl":300}}""")
        assertEquals(300, d.settings.cupMl)
        assertEquals(2000, d.settings.waterGoalMl)
        assertFails { appDataFromJson("{}") }
    }

    /** backup-iphone.json saiu do app do iPhone (dados de exemplo). */
    @Test fun `abre o backup feito no iPhone`() {
        val d = appDataFromJson(javaClass.getResource("/backup-iphone.json")!!.readText())
        val treino = d.blocks.first { it.title == "Treino" }
        assertEquals(listOf("Agachamento", "Supino"), treino.steps)
        assertEquals(at(8), treino.createdAt)
        assertNull(d.blocks.first { it.title == "Estudo" }.reminderLead)
        val log = d.log(day)
        assertEquals(BlockStatus.DONE, log.status[treino.id])
        assertEquals(setOf(0, 1), log.stepsDone[treino.id])
        assertEquals(700, log.moves[treino.id])
        assertEquals(at(9, 10), log.snoozes[d.tasks[0].id])
        assertEquals(250, log.waterMl)
        assertEquals(at(10), d.session?.startedAt)
        assertEquals(d, appDataFromJson(d.toJson()))
    }

    @Test fun `atividades criadas pela pessoa`() {
        val piano = Category("p", "Piano", "musica", "roxo")
        var d = base.saveActivity(piano).copy(blocks = listOf(block("Piano", piano, 600, 30), block("Almoço", Category.REFEICAO, 750, 45)))
        d = d.startSession(d.blocks[0], at(10), clock)
        val teclado = piano.copy(label = "Teclado", color = "menta")
        d = d.saveActivity(teclado)
        assertEquals(listOf(teclado), d.activities)
        assertEquals(teclado, d.blocks[0].category, "os blocos acompanham")
        assertEquals("Teclado", d.session?.category?.label)
        d = d.endSession(true, at(10, 31), clock)
        assertEquals(30, d.minutes(piano, 7, at(11), clock))
        assertEquals(d, appDataFromJson(d.toJson()))
        assertTrue("\"category\":\"refeicao\"" in d.toJson(), "as de fábrica continuam gravadas pelo nome")
        assertEquals("Teclado", d.deleteActivity("p").blocks[0].category.label, "apagar da lista não mexe na rotina")
        assertEquals(d, d.saveActivity(Category.TREINO), "as de fábrica não mudam")
        val iphone = """{"onboarded":true,"blocks":[],"activities":[{"id":"X","label":"Violão","icon":"musica","color":"rosa","hasTimer":false}]}"""
        assertEquals(listOf(Category("X", "Violão", "musica", "rosa", false)), appDataFromJson(iphone).activities)
        assertFails { appDataFromJson("""{"onboarded":true,"blocks":[],"activities":["xadrez"]}""") }
    }
    // endregion
    // region Rotina

    @Test fun `periodo longo tem rodadas de foco`() {
        val work = block("Trabalho", Category.TRABALHO, 540, 540)
        assertEquals(1080, work.endMinute)
        assertEquals(480, work.endingAt(1020).durationMinutes)
        var d = base.copy(blocks = listOf(work)).startSession(work, at(9), clock)
        assertEquals(3000.0, d.session?.plannedSeconds, "50 min de foco, não 9 horas")
        d = d.endSession(true, at(10), clock)
        assertNull(d.status(work.id, day), "o expediente continua")
        assertEquals(50, d.minutes(Category.TRABALHO, 1, at(10), clock))
        d = d.startSession(work, at(17, 30), clock).endSession(true, at(18, 25), clock)
        assertEquals(BlockStatus.DONE, d.status(work.id, day), "a última rodada fecha o dia de trabalho")
    }

    @Test fun `o dia mostra o tempo livre e o que acontece junto`() {
        val work = block("Trabalho", Category.TRABALHO, 540, 540)
        val coffee = block("Café", Category.REFEICAO, 540, 30)
        val lunch = block("Almoço", Category.REFEICAO, 750, 45)
        val read = block("Leitura", Category.ESTUDO, 10, 20)
        assertEquals(listOf(
            DaySlot.Free(510, 30), DaySlot.Block(work, null), DaySlot.Block(coffee, "Trabalho"),
            DaySlot.Block(lunch, "Trabalho"), DaySlot.Free(1080, 370), DaySlot.Block(read, null),
        ), dayPlan(listOf(read, lunch, coffee, work), 510, 40))
        assertEquals(listOf<DaySlot>(DaySlot.Free(420, 960)), dayPlan(emptyList(), 420, 1380))
    }

    @Test fun `a conversa monta a rotina`() {
        val all = suggestions(510, 40)
        assertEquals(all.size, all.map { it.title }.toSet().size)
        assertTrue(all.map { it.title }.containsAll(usualSuggestions))
        all.forEach { assertTrue(it.startMinute in 0 until 1440 && it.category.icon in Category.icons && it.category.color in Category.colors, it.title) }
        val own = customSuggestion(Category(label = "Violão"))
        val d = AppData().startRoutine(listOf(all[0], own, all.first { it.title == "Pet" }), Settings(), at(8))
        assertTrue(d.onboarded)
        assertEquals(listOf("Violão", "Pet"), d.activities.map { it.label })
        assertTrue(d.blocks.all { it.createdAt == at(8) })
        assertEquals("Quando você trabalha?", question(all[0]))
        assertEquals("Violão: quando é?", question(own))

        val first = AppData().starterTopics()
        assertEquals(usualSuggestions, first.filter { it.chosen }.map { it.title }.toSet())
        // Rever depois: o que existe vem marcado e continua o mesmo bloco.
        val used = d.move(own.id, 1200, day).setStatus(own.id, BlockStatus.DONE, day)
        val again = used.starterTopics()
        assertEquals(setOf("Trabalho", "Violão", "Pet"), again.filter { it.chosen }.map { it.title }.toSet())
        assertEquals(first.size + 1, again.size)
        val kept = again.filter { it.chosen }.flatMap { it.blocks }.map { if (it.id == own.id) it.copy(startMinute = 600) else it }
        val redone = used.startRoutine(kept, used.settings, at(9))
        assertEquals(at(8), redone.blocks.first { it.id == own.id }.createdAt)
        assertEquals(BlockStatus.DONE, redone.status(own.id, day))
        assertEquals(600, redone.blocksOn(day, clock).first { it.id == own.id }.startMinute)
        assertEquals(2, redone.activities.size)
    }

    @Test fun `atividade so de marcar tem aviso proprio`() {
        val d = base.copy(blocks = listOf(block("Remédio", Category(label = "Remédio", hasTimer = false), 600, 5, lead = 0)))
        assertEquals(listOf(Kind.CHECK), plan(d, at(9)).filter { it.day == day && it.title == "Remédio" }.map { it.kind })
    }
    // endregion
    // region Despertador

    @Test fun `entrega o que venceu e esquece o muito atrasado`() {
        val d = base.copy(blocks = listOf(block("Estudo", Category.ESTUDO, 600, 60, lead = 0)))
        assertEquals(1, Wake.due(d, clock, at(9, 59), at(10)).size)
        assertEquals(0, Wake.due(d, clock, at(10), at(10, 1)).size, "não repete")
        assertEquals(1, Wake.due(d, clock, at(8), at(10, 10)).size)
        assertEquals(0, Wake.due(d, clock, at(8), at(10, 30)).size, "aparelho ficou desligado")
    }

    @Test fun `acorda no lembrete no inicio no fim e na virada`() {
        val d = base.copy(blocks = listOf(block("Estudo", Category.ESTUDO, 600, 60, lead = 5)))
        assertEquals(at(9, 55), Wake.next(d, clock, at(9)))
        assertEquals(at(10), Wake.next(d, clock, at(9, 55)))
        assertEquals(at(11), Wake.next(d, clock, at(10)))
        assertEquals(clock.date(tomorrow, DayClock.CUTOFF_MINUTE), Wake.next(d, clock, at(11)))
    }

    @Test fun `aviso resolvido sai da central`() {
        val b = block("Estudo", Category.ESTUDO, 600, 60, lead = 0)
        val d = base.copy(blocks = listOf(b))
        val n = Wake.due(d, clock, at(9, 59), at(10)).single()
        assertFalse(Wake.isSettled(n, d, clock, at(10, 1)))
        assertTrue(Wake.isSettled(n, d.setStatus(b.id, BlockStatus.DONE, day), clock, at(10, 1)))
        assertTrue(Wake.isSettled(n, d.copy(session = ActiveSession(b.id, "Estudo", Category.ESTUDO, at(10), 3600.0)), clock, at(10, 1)))
        val end = PlannedNotification(Kind.SESSION_END, at(11), "", "", b.id, day, at(10))
        val running = d.copy(session = ActiveSession(b.id, "Estudo", Category.ESTUDO, at(10), 3600.0))
        assertFalse(Wake.isSettled(end, running, clock, at(11)))
        assertTrue(Wake.isSettled(end, running.extendSession(5, at(11)), clock, at(11)), "ganhou mais 5 min")
        assertTrue(Wake.isSettled(end, d, clock, at(11)), "sessão encerrada")
    }

    @Test fun `aviso de bloco adiado ou retirado sai da central`() {
        val b = block("Estudo", Category.ESTUDO, 600, 60, lead = 5)
        val d = base.copy(blocks = listOf(b))
        val n = Wake.due(d, clock, at(9, 54), at(9, 55)).single()
        assertFalse(Wake.isSettled(n, d, clock, at(9, 56)))
        assertTrue(Wake.isSettled(n, d.postpone(b.id, 30, day, at(9, 56), clock), clock, at(9, 56)))
        assertTrue(Wake.isSettled(n, d.deleteBlock(b.id), clock, at(9, 56)))
        val again = PlannedNotification(Kind.BLOCK, at(10, 5), "", "", b.id, day)
        assertFalse(Wake.isSettled(again, d, clock, at(10, 5)), "o lembrete repetido continua")
    }

    @Test fun `na folga so a rotina se cala`() {
        val b = block("Estudo", Category.ESTUDO, 600, 60, lead = 0)
        val d = base.copy(blocks = listOf(b), tasks = listOf(WorkTask(title = "Dentista", dueDay = day, dueMinute = 900, createdAt = at(8)))).setOff(1, at(8), clock)
        val n = Wake.due(d, clock, at(14, 59), at(15)).single()
        assertFalse(Wake.isSettled(n, d, clock, at(15)))
        assertTrue(Wake.isSettled(PlannedNotification(Kind.BLOCK, at(10), "", "", b.id, day), d, clock, at(15)))
    }

    @Test fun `acorda para encerrar o timer esquecido`() {
        val d = base.copy(session = ActiveSession(null, "Estudo", Category.ESTUDO, at(9), 3600.0))
        val wake = Wake.next(d, clock, at(10))
        assertEquals(at(11).plusSeconds(1), wake)
        assertNull(d.closeForgottenSession(wake, clock).session)
    }

    @Test fun `editar sem mudar o horario mantem o adiamento de hoje`() {
        val b = block("Treino", Category.TREINO, 1080, 60)
        val d = base.copy(blocks = listOf(b)).refreshPlan(at(9), clock).move(b.id, 1140, day)
        assertEquals(1140, d.saveBlock(b.copy(steps = listOf("Supino")), null, at(9), clock).blocksOn(day, clock).single().startMinute)
        assertEquals(1140, d.saveBlock(b.copy(steps = listOf("Supino")), 2, at(9), clock).blocksOn(day, clock).single().startMinute)
        assertEquals(1020, d.saveBlock(b.copy(startMinute = 1020), null, at(9), clock).blocksOn(day, clock).single().startMinute)
    }
    // endregion
    // region Silêncio

    @Test fun `o silencio acompanha o timer`() {
        var d = base.copy(quiet = mapOf("trabalho" to QuietRule(calls = QuietRule.People.CONTACTS)))
            .startSession("Estudo", Category.ESTUDO, 50, at(9), clock)
        assertNull(d.quietNow(at(9)), "estudo não foi escolhido")
        d = d.startSession("Relatório", Category.TRABALHO, 50, at(10), clock)
        assertEquals(QuietSpan(Category.TRABALHO, QuietRule(calls = QuietRule.People.CONTACTS), at(10, 50)), d.quietNow(at(10)))
        d = d.togglePause(at(10, 10))
        assertNull(d.quietNow(at(10, 12)), "na pausa o som volta")
        d = d.togglePause(at(10, 20))
        assertEquals(at(11), d.quietNow(at(10, 20))?.until, "a pausa empurra o fim")
        assertNull(d.quietNow(at(11)), "acabou o tempo")
        assertNull(d.endSession(true, at(11), clock).quietNow(at(11)))
    }

    @Test fun `o silencio entra no backup e sai com a atividade`() {
        val d = base.saveActivity(Category(id = "p", label = "Piano"))
            .copy(quiet = mapOf("p" to QuietRule(QuietRule.People.NONE, QuietRule.People.STARRED, false), "estudo" to QuietRule()))
        assertEquals(d, appDataFromJson(d.toJson()))
        assertTrue("\"calls\":\"starred\"" in d.toJson(), "mesmo formato do iPhone")
        assertEquals(mapOf("estudo" to QuietRule()), d.deleteActivity("p").quiet)
    }

    @Test fun `timer de um botao so`() {
        assertEquals(null, AppData().quickTimer(at(10), clock).session, "antes de montar a rotina, nada")
        val b = RoutineBlock(title = "Treino", category = Category.TREINO, startMinute = 600, durationMinutes = 60)
        val meal = RoutineBlock(title = "Almoço", category = Category.REFEICAO, startMinute = 720, durationMinutes = 30)
        var d = AppData(onboarded = true, blocks = listOf(b, meal)).quickTimer(at(10, 5), clock)
        assertEquals(b.id, d.session?.blockID, "o bloco de agora")
        d = d.quickTimer(at(10, 15), clock)
        assertEquals(true, d.session?.isPaused)
        d = d.quickTimer(at(10, 20), clock)
        assertEquals(false, d.session?.isPaused)
        d = d.quickTimer(at(11, 30), clock)
        assertEquals(null, d.session, "o que já acabou se conclui")
        assertEquals(BlockStatus.DONE, d.status(b.id, day))
        d = d.quickTimer(at(12, 10), clock)
        assertEquals("Estudo", d.session?.title, "refeição não tem timer: foco livre")
        assertEquals(null, d.session?.blockID)
    }
    // endregion
}
