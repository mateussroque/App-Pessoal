package app.pessoal.rotina.core

import java.time.Instant
import java.util.UUID

data class PlannedNotification(
    val kind: Kind,
    val date: Instant,
    val title: String,
    val body: String,
    val target: UUID?,
    val day: DayKey,
    /** Início da sessão a que o aviso se refere: um aviso antigo não pode mexer na sessão atual. */
    val session: Instant? = null,
    /** Chega sem som. */
    val quiet: Boolean = false,
) {
    enum class Kind { BLOCK, MEAL, CHECK, FOLLOW_UP, WATER, TASK, MORNING, EVENING, SESSION_END, ROUND_END, REST_END, STEP_END, PAUSED }

    val id: String get() = "$kind|${target ?: "-"}|${date.epochSecond}"
}

/**
 * Em vez de lembretes repetidos (que tocariam mesmo com o item já feito), o app recalcula a fila
 * inteira a cada ação. Mesmas regras de ReminderPlanner.swift, menos os avisos que só existem
 * por limites do iPhone (assinatura de 7 dias e fim da fila).
 */
object ReminderPlanner {
    const val LIMIT = 60

    fun plan(data: AppData, clock: DayClock, now: Instant, limit: Int = LIMIT): List<PlannedNotification> {
        if (!data.onboarded) return emptyList()
        val today = clock.key(now)
        val days = (0 until 7).map { clock.adding(it, today) }
        val main = (days.flatMap { blocks(data, clock, it) + tasks(data, clock, it) + summaries(data, clock, it, it == today) } +
            snoozed(data, today) + session(data, today, clock)).filter { it.date > now }

        // Água cede a vez quando outro aviso toca a menos de 10 minutos.
        // Durante o timer também: a água está na tela dele.
        val quietUntil = data.session?.takeIf { !it.isPaused }?.endDate?.let { maxOf(it, now) } ?: now
        val water = days.flatMap { water(data, clock, it, it == today) }
            .filter { w -> w.date > quietUntil && main.none { Math.abs(it.date.since(w.date)) < 600 } }

        return (main + water).sortedWith(compareBy({ it.date }, { it.id })).take(limit)
    }

    private fun blocks(data: AppData, clock: DayClock, key: DayKey): List<PlannedNotification> {
        val log = data.log(key)
        return data.blocksOn(key, clock).flatMap { b ->
            // Em sessão ou já marcado: nada a lembrar.
            val running = data.session?.let { it.blockID == b.id && clock.key(it.startedAt) == key } ?: false
            if (log.status[b.id] != null || running) return@flatMap emptyList()
            val start = clock.date(key, b.startMinute)
            val out = mutableListOf<PlannedNotification>()
            if (data.settings.blockReminders && b.reminderLead != null && b.id !in log.snoozes) {
                // Adiado para daqui a pouco ainda avisa.
                val lead = if (b.id in log.moves) minOf(b.reminderLead, 5) else b.reminderLead
                val whenText = if (lead == 0) "Agora" else "Às ${hhmm(b.startMinute)}"
                val extra = if (b.steps.isEmpty()) "" else " · ${b.steps.take(3).joinToString(", ")}"
                out += PlannedNotification(blockKind(b), start.plusMinutes(-lead), b.title,
                    "$whenText · ${durationText(b.durationMinutes)}$extra", b.id, key)
            }
            // Refeição já avisa na hora; perguntar depois seria notificar duas vezes a mesma coisa.
            if (data.settings.followUps && b.category.hasTimer) {
                val end = start.plusMinutes(b.durationMinutes)
                // "Feche o dia" já pergunta pelo que termina perto dele.
                val covered = data.settings.dailySummaries && end > evening(data, clock, key).plusMinutes(-30)
                // Se o adiamento passou do fim, só ele toca.
                if (!covered && (log.snoozes[b.id] ?: Instant.MIN) < end) {
                    out += PlannedNotification(PlannedNotification.Kind.FOLLOW_UP, end, "${b.title}: conseguiu fazer?",
                        "Marque em um toque para fechar este item.", b.id, key, quiet = true)
                }
            }
            out
        }
    }

    private fun blockKind(b: RoutineBlock) =
        when {
            b.category == Category.REFEICAO -> PlannedNotification.Kind.MEAL
            b.category.hasTimer -> PlannedNotification.Kind.BLOCK
            else -> PlannedNotification.Kind.CHECK
        }

    private fun tasks(data: AppData, clock: DayClock, key: DayKey): List<PlannedNotification> =
        data.tasks.mapNotNull { t ->
            if (t.doneAt != null || t.dueDay != key || t.dueMinute == null) null
            else PlannedNotification(PlannedNotification.Kind.TASK, clock.date(key, t.dueMinute), t.title,
                if (t.important) "Tarefa importante com prazo agora" else "Tarefa com prazo agora", t.id, key)
        }

    private fun summaries(data: AppData, clock: DayClock, key: DayKey, isToday: Boolean): List<PlannedNotification> {
        if (!data.settings.dailySummaries) return emptyList()
        fun evening(title: String, body: String) = PlannedNotification(PlannedNotification.Kind.EVENING, evening(data, clock, key), title, body.trim(), null, key)
        if (data.log(key).off) {
            // Depois de uns dias fora, a véspera da volta merece um aviso.
            val back = (1..2).all { data.log(clock.adding(-it, key)).off } && !data.log(clock.adding(1, key)).off
            val next = tomorrow(data, clock, key)
            return if (back && next.isNotEmpty()) listOf(evening("A rotina volta amanhã", next)) else emptyList()
        }
        val blocks = data.blocksOn(key, clock)
        val tasks = data.tasksForToday(key).size
        val first = blocks.firstOrNull()?.let { "Primeiro: ${it.title}, ${hhmm(it.startMinute)}." } ?: "Dia livre."
        val out = mutableListOf(PlannedNotification(PlannedNotification.Kind.MORNING,
            clock.date(key, data.settings.wakeMinute), "Bom dia! Seu dia está pronto",
            (if (blocks.isEmpty() && tasks == 0) "" else amount(blocks.size, tasks) + ". ") + first + holiday(key)?.let { " Hoje é feriado: $it." }.orEmpty() + lastWeek(data, clock, key, isToday), null, key))
        val pending = blocks.count { data.status(it.id, key) == null }
        if (!isToday || pending > 0 || tasks > 0) {
            out += evening("Feche o dia", (if (isToday) "Ainda em aberto: ${amount(pending, tasks)}." else "Marque o que ficou em aberto.") + tomorrow(data, clock, key))
        } else if (holiday(clock.adding(1, key)) != null) out += evening("Tudo feito por hoje", tomorrow(data, clock, key))
        return out
    }

    /** Na segunda, uma linha sobre a semana que passou. Só da véspera em diante, para não contar uma semana pela metade. */
    private fun lastWeek(data: AppData, clock: DayClock, key: DayKey, isToday: Boolean): String {
        if (clock.weekday(key) != 2 || (!isToday && clock.adding(-1, key) !in data.days)) return ""
        val week = (1..7).map { clock.adding(-it, key) }
        val good = week.count { (data.score(it) ?: 0.0) >= GOOD_DAY }
        val sessions = week.flatMap { data.log(it).sessions }
        val focus = sessions.sumOf { it.minutes }
        val met = data.allActivities.filter { a -> data.goals[a.id]?.let { goal -> sessions.filter { it.category.id == a.id }.sumOf { it.minutes } >= goal } ?: false }
        val parts = listOfNotNull(if (good > 0) plural(good, "dia bom", "dias bons") else null, if (focus > 0) "${durationText(focus)} de foco" else null)
        return if (parts.isEmpty()) "" else " Na semana passada: ${parts.joinToString(" e ")}." +
            if (met.isEmpty()) "" else " Objetivo batido: ${met.joinToString(", ") { it.label }}."
    }

    private fun evening(data: AppData, clock: DayClock, key: DayKey): Instant =
        clock.date(key, data.settings.sleepMinute).plusMinutes(-30)

    /** "2 blocos e 1 tarefa", sem dizer zero. */
    private fun amount(blocks: Int, tasks: Int) =
        listOfNotNull(if (blocks > 0) plural(blocks, "bloco", "blocos") else null, if (tasks > 0) plural(tasks, "tarefa", "tarefas") else null).joinToString(" e ")

    /** Dormir sabendo como o dia seguinte começa. */
    private fun tomorrow(data: AppData, clock: DayClock, key: DayKey): String {
        val next = clock.adding(1, key)
        if (data.log(next).off) return " Amanhã é folga."
        return holiday(next)?.let { " Amanhã é feriado: $it." }.orEmpty() +
            data.blocksOn(next, clock).firstOrNull()?.let { " Amanhã começa às ${hhmm(it.startMinute)}: ${it.title}." }.orEmpty()
    }

    /** O intervalo conta a partir do último copo; bater a meta silencia o resto do dia. */
    private fun water(data: AppData, clock: DayClock, key: DayKey, isToday: Boolean): List<PlannedNotification> {
        val s = data.settings
        val log = data.log(key)
        if (!s.waterReminders || log.off || s.waterEveryMinutes < 15 || log.waterMl >= s.waterGoalMl) return emptyList()
        val wake = clock.date(key, s.wakeMinute)
        val end = clock.date(key, s.sleepMinute).plusMinutes(-60)
        val body = if (isToday) "Faltam ${litros(s.waterGoalMl - log.waterMl)} para a meta de hoje."
            else "Meta do dia: ${litros(s.waterGoalMl)}."
        return generateSequence(maxOf(log.water.lastOrNull()?.at ?: wake, wake).plusMinutes(s.waterEveryMinutes)) {
            it.plusMinutes(s.waterEveryMinutes)
        }.takeWhile { it <= end }.map {
            PlannedNotification(PlannedNotification.Kind.WATER, it, "Hora da água", body, null, key)
        }.toList()
    }

    private fun snoozed(data: AppData, today: DayKey): List<PlannedNotification> {
        val log = data.log(today)
        return log.snoozes.mapNotNull { (id, date) ->
            val b = data.blocks.firstOrNull { it.id == id }
            val t = data.tasks.firstOrNull { it.id == id }
            val body = "Você pediu para lembrar de novo."
            when {
                b != null && !log.off && id !in log.removed && log.status[id] == null && data.session?.blockID != id ->
                    PlannedNotification(blockKind(b), date, b.title, body, id, today)
                t != null && t.doneAt == null -> PlannedNotification(PlannedNotification.Kind.TASK, date, t.title, body, id, today)
                else -> null
            }
        }
    }

    private fun session(data: AppData, today: DayKey, clock: DayClock): List<PlannedNotification> {
        val s = data.session ?: return emptyList()
        s.breakEndsAt?.let {
            return listOf(PlannedNotification(PlannedNotification.Kind.PAUSED, it, "A pausa acabou",
                "Mais ${durationText(((s.round ?: 0.0) / 60).toInt())} de ${s.title}?", s.blockID, today, s.startedAt))
        }
        if (s.pausedAt != null) return listOf(PlannedNotification(PlannedNotification.Kind.PAUSED, s.pausedAt.plusMinutes(15),
            "${s.title} está em pausa", "Continue de onde parou ou conclua.", s.blockID, today, s.startedAt))
        val training = s.category == Category.TREINO
        val end = PlannedNotification(if (training) PlannedNotification.Kind.SESSION_END else PlannedNotification.Kind.ROUND_END, s.endDate, "${s.title}: tempo concluído",
            if (training) "Conclua ou continue por mais 5 minutos." else "Conclua, faça uma pausa ou continue.", s.blockID, today, s.startedAt)
        val rest = s.restEndsAt?.takeIf { it < s.endDate }?.let {
            PlannedNotification(PlannedNotification.Kind.REST_END, it, "Descanso acabou", "Próxima série.", null, today, s.startedAt)
        }
        // O que acaba junto com o timer já tem o aviso dele.
        val steps = data.stepEnds(clock).filter { (at, _) -> at < s.endDate.plusSeconds(-5) }.map { (at, next) ->
            PlannedNotification(PlannedNotification.Kind.STEP_END, at, next ?: "Passos concluídos", if (next != null) "Próximo passo de ${s.title}" else s.title, null, today, s.startedAt)
        }
        return listOfNotNull(end, rest) + steps
    }
}

/**
 * No Android e no computador não existe fila no sistema: o app guarda um despertador só,
 * o próximo. Ao acordar, entrega o que venceu e marca o seguinte.
 */
object Wake {
    /** O que venceu desde a última conferência. Aviso muito atrasado (aparelho desligado) já não ajuda. */
    fun due(data: AppData, clock: DayClock, since: Instant, now: Instant): List<PlannedNotification> =
        ReminderPlanner.plan(data, clock, maxOf(since, now.plusMinutes(-15)), limit = Int.MAX_VALUE).filter { it.date <= now }

    /** Próximo aviso ou próxima mudança do que aparece na notificação fixa e nos widgets. */
    fun next(data: AppData, clock: DayClock, now: Instant): Instant {
        val today = clock.key(now)
        val edges = data.blocksOn(today, clock).flatMap {
            val start = clock.date(today, it.startMinute)
            listOf(start, start.plusMinutes(it.durationMinutes))
        }
        val turn = clock.date(clock.adding(1, today), DayClock.CUTOFF_MINUTE)
        val reminder = ReminderPlanner.plan(data, clock, now, limit = 1).firstOrNull()?.date
        // O timer esquecido se encerra uma hora depois do fim.
        val forgotten = data.session?.takeIf { !it.isPaused }?.endDate?.plusSeconds(3601)
        // No fim do timer, o som do aparelho volta.
        val end = data.session?.takeIf { !it.isPaused }?.endDate
        return (edges + listOfNotNull(turn, reminder, data.session?.restEndsAt, end, forgotten)).filter { it > now }.min()
    }

    /** Aviso já resolvido, que pode sair da central. */
    fun isSettled(n: PlannedNotification, data: AppData, clock: DayClock, now: Instant): Boolean {
        val s = data.session
        return when {
            n.kind == PlannedNotification.Kind.WATER -> data.log(n.day).water.any { it.at > n.date }
            // Avisos de timer só valem para a sessão atual; o do descanso, só para o último descanso.
            n.session != null -> s == null || s.startedAt != n.session || when (n.kind) {
                PlannedNotification.Kind.REST_END -> s.restEndsAt != n.date
                PlannedNotification.Kind.STEP_END -> now.since(n.date) > 60
                PlannedNotification.Kind.PAUSED -> !s.isPaused
                else -> s.endDate > now
            }
            n.target == null -> false
            else -> {
                val task = data.tasks.firstOrNull { it.id == n.target }
                val block = data.blocksOn(n.day, clock).firstOrNull { it.id == n.target }
                // Horário mudado para mais tarde: quem vale é o próximo aviso, não este.
                val planned = when {
                    task != null -> if (task.dueDay != null && task.dueMinute != null) clock.date(task.dueDay, task.dueMinute) else null
                    block != null -> clock.date(n.day, block.startMinute).plusMinutes(-(block.reminderLead ?: 0))
                    else -> return true
                }
                task?.doneAt != null || data.status(n.target, n.day) != null || s?.blockID == n.target || planned != null && planned > n.date
            }
        }
    }
}
