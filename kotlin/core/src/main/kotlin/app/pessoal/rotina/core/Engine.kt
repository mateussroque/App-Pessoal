package app.pessoal.rotina.core

import java.time.Instant
import java.util.UUID

// Mesmas regras de Core/Sources/RotinaCore/Engine.swift. Mudou lá, muda aqui, e vice-versa.

// region Consultas

/**
 * Blocos valendo neste dia, já com o horário trocado se algum foi adiado.
 * Para editar a rotina use [AppData.blocks], que guarda o horário original.
 */
fun AppData.blocksOn(key: DayKey, clock: DayClock): List<RoutineBlock> {
    val log = days[key]
    if (log?.off == true) return emptyList()
    val weekday = clock.weekday(key)
    return blocks
        .map { b -> log?.moves?.get(b.id)?.let { b.copy(startMinute = it) } ?: b }
        .filter { b ->
            b.isActive && weekday in b.weekdays && log?.removed?.contains(b.id) != true &&
                (b.createdAt == null || clock.date(key, b.startMinute).plusMinutes(b.durationMinutes) > b.createdAt)
        }
        // No mesmo horário, o mais curto por último: é ele que ganha o destaque (o café, não o expediente).
        .sortedWith(dayOrder)
}

internal val dayOrder = compareBy<RoutineBlock>({ DayClock.order(it.startMinute) }, { -it.durationMinutes }, { it.title })

fun AppData.log(key: DayKey): DayLog = days[key] ?: DayLog()

fun AppData.status(id: UUID, key: DayKey): BlockStatus? = days[key]?.status?.get(id)

/** Bloco pendente que está acontecendo agora (o que começou por último vence). */
fun AppData.currentBlock(now: Instant, clock: DayClock): RoutineBlock? {
    val key = clock.key(now)
    return blocksOn(key, clock).lastOrNull {
        val start = clock.date(key, it.startMinute)
        status(it.id, key) == null && start <= now && now < start.plusMinutes(it.durationMinutes)
    }
}

fun AppData.nextBlock(now: Instant, clock: DayClock): RoutineBlock? {
    val key = clock.key(now)
    return blocksOn(key, clock).firstOrNull { status(it.id, key) == null && clock.date(key, it.startMinute) > now }
}

/** O que acontece junto com o que está em destaque: "com Café da manhã". Tomar café trabalhando é normal. */
fun AppData.alongside(now: Instant, clock: DayClock): String? {
    val key = clock.key(now)
    val pending = blocksOn(key, clock).filter { status(it.id, key) == null }
    val main = if (session != null) session.blockID else currentBlock(now, clock)?.id
    val others = if (session != null || main != null) pending.filter {
        val start = clock.date(key, it.startMinute)
        it.id != main && start <= now && now < start.plusMinutes(it.durationMinutes)
    } else {
        val next = nextBlock(now, clock) ?: return null
        pending.filter { it.id != next.id && it.startMinute == next.startMinute }
    }
    val first = others.firstOrNull() ?: return null
    return "com ${first.title}" + if (others.size > 1) " e mais ${others.size - 1}" else ""
}

val taskOrder: Comparator<WorkTask> = compareBy(
    { !it.important }, { it.dueDay ?: "9999" }, { it.dueMinute ?: 9999 }, { it.createdAt },
)

/** Tarefas abertas com prazo hoje ou vencidas, importantes primeiro. */
fun AppData.tasksForToday(key: DayKey): List<WorkTask> =
    tasks.filter { it.doneAt == null && it.dueDay != null && it.dueDay <= key }.sortedWith(taskOrder)

// endregion
// region Ações

internal fun AppData.onDay(key: DayKey, change: DayLog.() -> DayLog): AppData = copy(days = days + (key to log(key).change()))

private fun <V> Map<UUID, V>.with(id: UUID, value: V?): Map<UUID, V> = if (value == null) this - id else this + (id to value)

/** Atualiza o plano de hoje. Dias passados ficam congelados. */
fun AppData.refreshPlan(now: Instant, clock: DayClock): AppData {
    if (!onboarded) return this
    val key = clock.key(now)
    return onDay(key) { copy(plannedIDs = blocksOn(key, clock).map { it.id }, waterGoalMl = settings.waterGoalMl) }
}

fun AppData.setStatus(id: UUID, status: BlockStatus?, key: DayKey): AppData =
    onDay(key) { copy(status = this.status.with(id, status), snoozes = snoozes - id) }

fun AppData.toggleStep(id: UUID, index: Int, key: DayKey): AppData = onDay(key) {
    val set = stepsDone[id].orEmpty()
    copy(stepsDone = stepsDone + (id to if (index in set) set - index else set + index))
}

fun AppData.addWater(ml: Int, now: Instant, clock: DayClock): AppData =
    if (ml <= 0) this else onDay(clock.key(now)) { copy(water = water + WaterEntry(ml, now)) }

fun AppData.undoWater(now: Instant, clock: DayClock): AppData = onDay(clock.key(now)) { copy(water = water.dropLast(1)) }

/** Atrasada que pode mudar de dia. As que se repetem ficam: o dia e a hora delas são os das próximas vezes. */
fun WorkTask.movable(today: DayKey): Boolean = doneAt == null && repeats == null && dueDay != null && dueDay < today

/** As atrasadas passam para hoje, sem a hora que já passou. */
fun AppData.bringForward(today: DayKey): AppData =
    copy(tasks = tasks.map { if (it.movable(today)) it.copy(dueDay = today, dueMinute = null) else it })

/** Desfaz a mudança de dia ou a exclusão destas tarefas. Quem foi concluída nesse meio-tempo continua concluída. */
fun AppData.restore(before: List<WorkTask>): AppData {
    val old = before.associateBy { it.id }
    val here = tasks.map { it.id }.toSet()
    return copy(tasks = tasks.map { t -> old[t.id]?.let { t.copy(dueDay = it.dueDay, dueMinute = it.dueMinute) } ?: t } + before.filter { it.id !in here })
}

fun AppData.addTask(title: String, due: DayKey?, now: Instant): AppData {
    val t = title.trim()
    return if (t.isEmpty()) this else copy(tasks = tasks + WorkTask(title = t, dueDay = due, createdAt = now))
}

fun AppData.snooze(id: UUID, minutes: Int, key: DayKey, now: Instant): AppData =
    onDay(key) { copy(snoozes = snoozes + (id to now.plusMinutes(minutes))) }

// endregion
// region Quando o dia sai do plano

/** Adia só neste dia. O que já passou da hora conta a partir de agora. */
fun AppData.postpone(id: UUID, minutes: Int, key: DayKey, now: Instant, clock: DayClock): AppData =
    postponed(id, minutes, key, now, clock)?.let { move(id, it, key) } ?: this

fun AppData.move(id: UUID, minute: Int?, key: DayKey): AppData {
    val original = blocks.firstOrNull { it.id == id }?.startMinute
    return onDay(key) {
        copy(moves = moves.with(id, minute.takeIf { it != original }), snoozes = snoozes - id, status = status - id)
    }
}

/** Folga a partir de hoje. Zero dias = volta à rotina, ou desmarca a próxima folga. */
fun AppData.setOff(days: Int, now: Instant, clock: DayClock): AppData {
    val today = clock.key(now)
    if (days > 0) return setOff(today, clock.adding(days - 1, today), clock)
    val off = timeOff(today, clock) ?: return this
    return copy(days = this.days.mapValues { (k, v) -> if (k in off) v.copy(off = false) else v })
}

/** Férias com data marcada. */
fun AppData.setOff(first: DayKey, last: DayKey, clock: DayClock): AppData =
    generateSequence(first) { clock.adding(1, it) }.takeWhile { it <= last }.fold(this) { d, key -> d.onDay(key) { copy(off = true) } }

/** A folga em andamento ou a próxima marcada: do primeiro dia, de hoje em diante, ao último. */
fun AppData.timeOff(today: DayKey, clock: DayClock): ClosedRange<DayKey>? {
    val first = days.filter { (k, v) -> k >= today && v.off }.keys.minOrNull() ?: return null
    return first..generateSequence(first) { clock.adding(1, it) }.takeWhile { log(it).off }.last()
}

// endregion
// region Editar a rotina

/** [onlyOn] preenchido muda só aquele dia da semana: ele sai do bloco original e vira uma cópia. */
fun AppData.saveBlock(b: RoutineBlock, onlyOn: Int?, now: Instant, clock: DayClock): AppData {
    val today = clock.key(now)
    val old = blocks.firstOrNull { it.id == b.id } ?: return copy(blocks = blocks + b)
    if (onlyOn == null || old.weekdays.size <= 1 || onlyOn !in old.weekdays) {
        val saved = copy(blocks = blocks.map { if (it.id == b.id) b else it })
        // Só um horário novo desfaz o adiamento de hoje.
        return if (today in days && b.startMinute != old.startMinute) saved.onDay(today) { copy(moves = moves - b.id) } else saved
    }
    val twin = b.copy(id = UUID.randomUUID(), weekdays = setOf(onlyOn))
    val split = copy(blocks = blocks.map { if (it.id == b.id) old.copy(weekdays = old.weekdays - onlyOn) else it } + twin)
    if (clock.weekday(today) != onlyOn || today !in days) return split
    // O que já foi marcado hoje acompanha a cópia.
    fun <V> Map<UUID, V>.follow() = with(twin.id, this[b.id]) - b.id
    return split.copy(session = session?.let { if (it.blockID == b.id) it.copy(blockID = twin.id) else it }).onDay(today) {
        copy(status = status.follow(), stepsDone = stepsDone.follow(), snoozes = snoozes.follow(),
            removed = if (b.id in removed) removed - b.id + twin.id else removed,
            moves = if (b.startMinute == old.startMinute) moves.follow() else moves - b.id)
    }
}

fun AppData.deleteBlock(id: UUID, onlyOn: Int? = null): AppData {
    val b = blocks.firstOrNull { it.id == id } ?: return this
    return if (onlyOn != null && b.weekdays.size > 1)
        copy(blocks = blocks.map { if (it.id == id) it.copy(weekdays = it.weekdays - onlyOn) else it })
    else copy(blocks = blocks.filter { it.id != id })
}

// endregion
// region Sessão (uma por vez)

fun AppData.startSession(
    title: String, category: Category, minutes: Int, now: Instant, clock: DayClock, blockID: UUID? = null,
): AppData {
    // O timer que chegou ao fim vale como feito, mesmo sem o toque em Concluir.
    val closed = session?.let { endSession(it.isComplete(now), now, clock) } ?: this
    return closed.copy(session = ActiveSession(blockID, title, category, now, maxOf(1, minutes) * 60.0))
}

fun AppData.startSession(block: RoutineBlock, now: Instant, clock: DayClock): AppData =
    startSession(block.title, block.category, block.focusMinutes, now, clock, block.id).let { d -> d.copy(session = d.session!!.copy(plannedSeconds = block.timerSeconds)) }

fun AppData.startSession(task: WorkTask, category: Category, minutes: Int, now: Instant, clock: DayClock): AppData =
    startSession(task.title, category, minutes, now, clock).let { d -> d.copy(session = d.session!!.copy(taskID = task.id)) }

/**
 * Um botão só, fora do app: pausa ou continua o que está valendo, conclui o que já acabou
 * ou começa o bloco de agora. Sem nada na hora, começa 25 min de estudo.
 */
fun AppData.quickTimer(now: Instant, clock: DayClock): AppData {
    if (!onboarded) return this
    session?.let { return if (it.isOver(now) && !it.isPaused) endSession(true, now, clock) else togglePause(now) }
    val block = currentBlock(now, clock)?.takeIf { it.category.hasTimer }
    return if (block != null) startSession(block, now, clock) else startSession(Category.ESTUDO.label, Category.ESTUDO, 25, now, clock)
}

fun AppData.togglePause(now: Instant): AppData {
    val s = session ?: return this
    return copy(session = when {
        s.pausedAt != null -> s.copy(pausedSeconds = s.pausedSeconds + now.since(s.pausedAt), pausedAt = null, restEndsAt = null)
        !s.isOver(now) -> s.copy(pausedAt = now, restEndsAt = null)
        else -> s
    })
}

fun AppData.extendSession(minutes: Int, now: Instant): AppData {
    val s = session ?: return this
    // Já tinha acabado: o intervalo parado não conta como tempo feito.
    val idle = if (!s.isPaused && now > s.endDate) now.since(s.endDate) else 0.0
    return copy(session = s.copy(pausedSeconds = s.pausedSeconds + idle, plannedSeconds = s.plannedSeconds + minutes * 60.0))
}

/** Descansar perto do fim (ou depois dele) prova que o treino continua: soma 5 minutos. */
fun AppData.startRest(seconds: Int, now: Instant): AppData {
    val s = session?.takeIf { !it.isPaused } ?: return this
    val end = now.plusSeconds(seconds.toLong())
    val d = if (end >= s.endDate) extendSession(5, now) else this
    return d.copy(session = d.session?.copy(restEndsAt = end))
}

const val BREAK_MINUTES = 5

/** Pausa entre rodadas de foco: para no fim da que acabou e já deixa pronta mais uma do mesmo tamanho. */
fun AppData.startBreak(now: Instant, minutes: Int = BREAK_MINUTES): AppData {
    val s = session?.takeIf { !it.isPaused && it.isOver(now) } ?: return this
    val round = s.round ?: s.plannedSeconds
    return copy(session = s.copy(pausedAt = s.endDate, restEndsAt = now.plusMinutes(minutes), round = round, plannedSeconds = s.plannedSeconds + round))
}

/** Fecha a sessão esquecida: terminada há mais de 1 h ou deixada aberta de um dia para o outro. */
fun AppData.closeForgottenSession(now: Instant, clock: DayClock): AppData {
    val s = session ?: return this
    val over = s.isOver(now)
    val otherDay = clock.key(s.startedAt) != clock.key(now)
    val forgotten = if (over) otherDay || now.since(s.endDate) > 3600 else otherDay && s.isPaused
    return if (forgotten) endSession(s.isComplete(now), now, clock) else this
}

/** Encerra e registra o tempo. [completed] também marca o bloco como feito. */
fun AppData.endSession(completed: Boolean, now: Instant, clock: DayClock): AppData {
    val s = session ?: return this
    val key = clock.key(s.startedAt)
    val seconds = s.elapsed(now)
    var d = copy(session = null)
    if (seconds >= 60) d = d.onDay(key) {
        copy(sessions = sessions + SessionRecord(s.title, s.category, (seconds / 60).toInt(), s.startedAt))
    }
    return if (completed && s.blockID != null && !isStillOpen(s.blockID, key, now, clock)) d.setStatus(s.blockID, BlockStatus.DONE, key) else d
}

/** Uma rodada de foco não conclui o expediente: ele só se conclui no fim, ou quando a pessoa marca. */
private fun AppData.isStillOpen(id: UUID, key: DayKey, now: Instant, clock: DayClock): Boolean {
    val b = blocksOn(key, clock).find { it.id == id }?.takeIf { it.isLong } ?: return false
    return now < clock.date(key, b.startMinute).plusMinutes(b.durationMinutes)
}

// endregion
// region Atividades

val AppData.allActivities: List<Category> get() = Category.builtIn + activities

/** Cria ou muda. Os blocos que já usam a atividade acompanham. */
fun AppData.saveActivity(a: Category): AppData = if (a.isBuiltIn) this else copy(
    activities = if (activities.any { it.id == a.id }) activities.map { if (it.id == a.id) a else it } else activities + a,
    blocks = blocks.map { if (it.category.id == a.id) it.copy(category = a) else it },
    session = session?.let { if (it.category.id == a.id) it.copy(category = a) else it },
)

/** Sai da lista de escolha. Os blocos que a usam continuam como estão. */
fun AppData.deleteActivity(id: String): AppData = copy(activities = activities.filter { it.id != id }, quiet = quiet - id, goals = goals - id)

// endregion
// region Silêncio

/** O que deveria estar silenciado agora: só com o timer correndo. Pausa e tempo esgotado devolvem o som. */
fun AppData.quietNow(now: Instant): QuietSpan? {
    val s = session?.takeIf { !it.isPaused && !it.isOver(now) } ?: return null
    return quiet[s.category.id]?.let { QuietSpan(s.category, it, s.endDate) }
}

// endregion
// region Progresso

const val GOOD_DAY = 0.7

/** 0…1. Cada bloco vale 1 item e a água vale 1 item. null = dia sem registro. */
fun AppData.score(key: DayKey): Double? {
    val log = days[key]?.takeIf { it.waterGoalMl > 0 && !it.off } ?: return null
    val points = log.plannedIDs.sumOf { log.status[it]?.points ?: 0.0 }
    val water = minOf(1.0, log.waterMl.toDouble() / log.waterGoalMl)
    return (points + water) / (log.plannedIDs.size + 1)
}

/** Dias seguidos com pelo menos 70%. Hoje só soma; não quebra enquanto não acabou. */
fun AppData.streak(now: Instant, clock: DayClock): Int {
    fun good(key: DayKey) = (score(key) ?: 0.0) >= GOOD_DAY
    var key = clock.key(now)
    var count = if (good(key)) 1 else 0
    key = clock.adding(-1, key)
    while (days[key]?.off == true || good(key)) {
        if (days[key]?.off != true) count++
        key = clock.adding(-1, key)
    }
    return count
}

fun AppData.minutes(category: Category, lastDays: Int, now: Instant, clock: DayClock): Int {
    val today = clock.key(now)
    return (0 until lastDays).sumOf { i ->
        log(clock.adding(-i, today)).sessions.filter { it.category.id == category.id }.sumOf { it.minutes }
    }
}

/** Foco desde segunda-feira: é o que conta para o objetivo da semana. */
fun AppData.weekMinutes(category: Category, now: Instant, clock: DayClock): Int = minutes(category, (clock.weekday(clock.key(now)) + 5) % 7 + 1, now, clock)

/** Zero tira o objetivo. */
fun AppData.setGoal(minutes: Int, category: Category): AppData = copy(goals = if (minutes > 0) goals + (category.id to minutes) else goals - category.id)

// endregion

/** Um dia de exemplo, para testes e demonstração. */
fun starterBlocks(wake: Int, sleep: Int, categories: Set<Category>, createdAt: Instant? = null): List<RoutineBlock> {
    val uteis = (2..6).toSet()
    val todos = (1..7).toSet()
    fun block(title: String, c: Category, start: Int, duration: Int, days: Set<Int> = todos, lead: Int = 5) =
        RoutineBlock(title = title, category = c, weekdays = days, startMinute = start, durationMinutes = duration,
            reminderLead = lead, createdAt = createdAt)
    return listOf(
        block("Café da manhã", Category.REFEICAO, (wake + 30) % 1440, 30, lead = 0),
        block("Almoço", Category.REFEICAO, 750, 45, lead = 0),
        block("Lanche", Category.REFEICAO, 960, 20, lead = 0),
        block("Jantar", Category.REFEICAO, 1170, 40, lead = 0),
        block("Prioridades do trabalho", Category.TRABALHO, 540, 50, uteis),
        block("Treino", Category.TREINO, 1080, 60, setOf(2, 4, 6), lead = 15),
        block("Estudo", Category.ESTUDO, 1230, 50, uteis),
        block("Preparar o amanhã", Category.PESSOAL, (sleep - 45 + 1440) % 1440, 15),
    ).filter { it.category in categories }
}
