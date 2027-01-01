package app.pessoal.rotina.ui

import app.pessoal.rotina.core.*
import java.time.Instant

/** Dia comum com seis dias de histórico, só para testes e imagens. Os dados são inventados. */
fun demoDay(now: Instant, clock: DayClock): AppData {
    val blocks = starterBlocks(390, 1350, Category.builtIn.toSet()).map {
        it.copy(weekdays = (1..7).toSet(), steps = if (it.category == Category.TREINO) listOf("Aquecer 5 min", "Supino 4x10", "Remada 4x10") else emptyList())
    }
    var d = AppData(onboarded = true, blocks = blocks)
    val today = clock.key(now)
    for (back in 6 downTo 0) {
        val key = clock.adding(-back, today)
        d = d.refreshPlan(clock.date(key, 720), clock)
        d.blocksOn(key, clock).forEachIndexed { i, b ->
            val start = clock.date(key, b.startMinute)
            if (start.plusSeconds(b.durationMinutes * 60L) <= now && b.title != "Lanche" && ((i + back) % 4 != 0 || back == 0)) {
                d = d.setStatus(b.id, BlockStatus.DONE, key)
                if (b.category.hasTimer) d = d.copy(days = d.days + (key to d.log(key).let {
                    it.copy(sessions = it.sessions + SessionRecord(b.title, b.category, b.durationMinutes, if (b.category == Category.TREINO) start.plusSeconds(70 * 60) else start))
                }))
            }
        }
        if (back in setOf(2, 5)) d = d.setLoad("supino", if (back == 5) 40_000 else 42_500, key).setLoad("remada", 35_000, key)
        repeat(if (back == 4) 4 else 7) { cup ->
            val at = clock.date(key, 420 + cup * 120)
            if (at <= now) d = d.addWater(250, at, clock)
        }
    }
    d = d.setGoal(300, Category.ESTUDO).setGoal(180, Category.TREINO)
    d = d.setNote("Treino mais leve, joelho incomodando. Estudo rendeu.", clock.adding(-1, today)).setNote("Reunião atrasou tudo, mas almocei na hora.", clock.adding(-4, today))
    d = d.addTask("Enviar relatório semanal", today, now).addTask("Responder e-mails pendentes", today, now)
        .addTask("Organizar apresentação", clock.adding(1, today), now)
        .run { copy(tasks = tasks.dropLast(1) + tasks.last().copy(items = listOf(TaskItem(text = "Roteiro", done = true), TaskItem(text = "Slides"), TaskItem(text = "Ensaiar em voz alta")))) }
    return d.copy(tasks = d.tasks.mapIndexed { i, t -> if (i == 0) t.copy(important = true, repeats = TaskRepeat(setOf(clock.weekday(today)))) else t })
}
