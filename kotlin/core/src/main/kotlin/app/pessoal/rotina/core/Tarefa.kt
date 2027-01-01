package app.pessoal.rotina.core

import java.time.LocalDate

// Mesmas regras de Core/Sources/RotinaCore/Fala.swift. Casos em Core/Tests/RotinaCoreTests/tarefas.json.

/** "Ligar pro dentista amanhã às 15h": o que fazer, separado de quando. */
data class SpokenTask(val title: String, val day: DayKey? = null, val minute: Int? = null, val important: Boolean = false, val repeats: TaskRepeat? = null, val items: List<String> = emptyList())

private val MONTHS = listOf("janeiro", "fevereiro", "marco", "abril", "maio", "junho", "julho", "agosto", "setembro", "outubro", "novembro", "dezembro")

/** Um pedaço do texto que diz quando, e o que ele quer dizer. */
private class When(val to: Int, val day: LocalDate? = null, val minute: Int? = null, val time: SaidTime? = null, val repeats: TaskRepeat? = null)

fun hearTask(text: String, today: DayKey, nowMinute: Int): SpokenTask {
    val r = Reader(text)
    val base = LocalDate.parse(today)
    val used = BooleanArray(r.tokens.size)
    var day: LocalDate? = null; var minute: Int? = null; var time: SaidTime? = null; var important = false; var repeats: TaskRepeat? = null
    var i = 0
    while (i < r.tokens.size) {
        val found = again(r, i, base, day == null).takeIf { repeats == null } ?: date(r, i, base).takeIf { day == null } ?: hour(r, i, day != null || repeats != null).takeIf { minute == null && time == null }
        // "Sexta e sábado" são dois dias: uma tarefa só tem um, então fica no nome.
        if (found == null) { i = r.days(i)?.takeIf { it.days.size > 1 }?.to ?: (i + 1); continue }
        // "até sexta", "para amanhã": a ligação vai junto.
        val from = if (i > 0 && !used[i - 1] && r.t(i - 1) in setOf("ate", "para", "pra", "pro", "em", "na", "no", "de")) i - 1 else i
        for (k in from until found.to) used[k] = true
        day = found.day ?: day; minute = found.minute ?: minute; time = found.time ?: time; repeats = found.repeats ?: repeats
        i = found.to
    }
    val left = r.tokens.indices.filter { !used[it] }.toMutableList()
    fun trim() { while (left.isNotEmpty() && r.t(left.last()) in setOf(",", "-", "–", ";", ":", "e", ".")) left.removeAt(left.lastIndex); while (left.isNotEmpty() && r.t(left.first()) in setOf(",", "-", "–", ";", ":", "e", ".")) left.removeAt(0) }
    trim()
    while (left.size > 1 && r.t(left.last()) in setOf("urgente", "importante", "!")) { important = true; left.removeAt(left.lastIndex); trim() }
    while (left.size > 1 && r.t(left.first()) in setOf("urgente", "importante", "!")) { important = true; left.removeAt(0); trim() }
    if (left.isEmpty()) return SpokenTask(text.trim().replaceFirstChar { it.uppercaseChar() })

    val title = StringBuilder()
    left.forEachIndexed { n, k ->
        val before = left.getOrNull(n - 1)
        if (before != null) title.append(if (before == k - 1) r.raw.substring(r.tokens[before].to, r.tokens[k].from) else " ")
        title.append(r.raw, r.tokens[k].from, r.tokens[k].to)
    }
    time?.let { t ->
        minute = when {
            t.exact || t.period != null -> minutes(t)
            t.hour == 12 -> 720 + t.minute
            // Quem anota "às 4" quer dizer 16h; e "às 9", se já passou das 9 hoje, é outro dia.
            else -> (if (t.hour < 7) t.hour + 12 else t.hour) * 60 + t.minute
        }
    }
    repeats?.let { again ->
        // "Toda semana" vale para o dia dito ou, sem ele, para o de hoje.
        val first = if (minute == null || DayClock.order(minute!!) > DayClock.order(nowMinute)) base else base.plusDays(1)
        if (again == EVERY_WEEK) repeats = TaskRepeat(setOf((day ?: base).sunday))
        if (day == null) day = if (repeats!!.days.isEmpty()) base else (0L..6L).map { first.plusDays(it) }.first { it.sunday in repeats!!.days }
    }
    if (day == null && minute != null) day = if (DayClock.order(minute!!) > DayClock.order(nowMinute)) base else base.plusDays(1)
    val name = title.toString().trim().replaceFirstChar { it.uppercaseChar() }
    val (short, items) = splitItems(name) ?: (name to emptyList())
    return SpokenTask(short, day?.toString(), minute, important, repeats, items)
}

private val EVERY_WEEK = TaskRepeat()
private val LocalDate.sunday: Int get() = dayOfWeek.value % 7 + 1
private val PLURAL = setOf("segundas", "tercas", "quartas", "quintas", "sextas", "sabados", "domingos", "uteis", "diariamente")

/** "Todo dia 5", "toda segunda", "todo mês": só com uma palavra que diga que repete. */
private fun again(r: Reader, i: Int, today: LocalDate, undated: Boolean): When? {
    when (r.t(i)) { "mensalmente" -> return When(i + 1, repeats = TaskRepeat.MONTHLY); "anualmente" -> return When(i + 1, repeats = TaskRepeat.YEARLY); "semanalmente" -> return When(i + 1, repeats = EVERY_WEEK) }
    val every = r.t(i).let { it.startsWith("tod") || it == "cada" }
    if (every) {
        val k = if (r.t(i + 1) in setOf("os", "as")) i + 2 else i + 1
        when (r.t(k)) {
            "mes", "meses" -> return When(k + 1, repeats = TaskRepeat.MONTHLY)
            "ano", "anos" -> return When(k + 1, repeats = TaskRepeat.YEARLY)
            "semana", "semanas" -> return When(k + 1, repeats = EVERY_WEEK)
        }
        if (undated && r.t(k) == "dia" && r.t(k + 1).toIntOrNull() != null) date(r, k, today)?.let {
            return When(it.to, it.day, repeats = if (it.to > k + 2) TaskRepeat.YEARLY else TaskRepeat.MONTHLY)
        }
    }
    val said = r.days(i) ?: return null
    if (!every && (i until said.to).none { r.t(it) in PLURAL } || said.days.isEmpty()) return null
    return When(said.to, repeats = TaskRepeat(said.days))
}

private fun date(r: Reader, i: Int, today: LocalDate): When? {
    fun number(k: Int) = r.t(k).toIntOrNull()
    fun next(weekday: Int): LocalDate { var d = today.plusDays(1); while (d.dayOfWeek.value % 7 + 1 != weekday) d = d.plusDays(1); return d }
    fun of(day: Int, month: Int?, year: Int? = null): LocalDate? = runCatching {
        if (year != null) return@runCatching LocalDate.of(if (year < 100) 2000 + year else year, month!!, day)
        var d = LocalDate.of(today.year, month ?: today.monthValue, day)
        if (d < today) d = if (month != null) d.plusYears(1) else d.plusMonths(1)
        d.takeIf { it.dayOfMonth == day }
    }.getOrNull()

    if (r.t(i) == "hoje") return When(i + 1, today)
    if (r.t(i) == "depois" && r.t(i + 1) == "de" && r.t(i + 2) == "amanha") return When(i + 3, today.plusDays(2))
    if (r.t(i) == "amanha") return When(i + 1, today.plusDays(1))
    if (r.t(i) == "semana" && r.t(i + 1) == "que" && r.t(i + 2) == "vem") return When(i + 3, next(2))
    if (r.t(i) == "proxima" && r.t(i + 1) == "semana") return When(i + 2, next(2))
    val ahead = if (r.t(i) == "em") i + 1 else if (r.t(i) == "daqui" && r.t(i + 1) == "a") i + 2 else -1
    if (ahead > 0) number(ahead)?.takeIf { it in 1..365 }?.let { n ->
        if (r.t(ahead + 1).startsWith("dia")) return When(ahead + 2, today.plusDays(n.toLong()))
        if (r.t(ahead + 1).startsWith("semana")) return When(ahead + 2, today.plusWeeks(n.toLong()))
    }
    // "dia 5", "dia 5 de março", "5 de março", "5/3", "5/3/2027"
    val named = r.t(i) == "dia"
    val k = if (named) i + 1 else i
    number(k)?.takeIf { it in 1..31 }?.let { n ->
        val month = MONTHS.indexOf(r.t(k + 2)) + 1
        if (r.t(k + 1) == "de" && month > 0) return of(n, month)?.let { When(k + 3, it) }
        if (r.t(k + 1) == "/") number(k + 2)?.let { m ->
            val year = if (r.t(k + 3) == "/") number(k + 4) else null
            return of(n, m, year)?.let { When(if (year != null) k + 5 else k + 3, it) }
        }
        if (named) return of(n, null)?.let { When(k + 1, it) }
    }
    val lead = if (r.t(i) in setOf("na", "no") && r.t(i + 1) in setOf("proxima", "proximo")) i + 2 else if (r.t(i) in setOf("proxima", "proximo")) i + 1 else i
    val said = r.days(lead)?.takeIf { it.days.size == 1 } ?: return null
    // "Segunda" sozinha é o que a pessoa quer fazer, não quando.
    if (i == 0 && said.to == r.tokens.size) return null
    val end = if (r.t(said.to) == "que" && r.t(said.to + 1) == "vem") said.to + 2 else said.to
    return When(end, next(said.days.first()))
}

private fun hour(r: Reader, i: Int, dated: Boolean): When? {
    if (r.length(i) != null) return null
    r.time(i)?.let { p -> return When(p.to, time = p.start ?: p.end) }
    val period = if (r.t(i) in setOf("a", "de", "pela") && r.t(i + 1) in setOf("manha", "tarde", "noite")) r.t(i + 1) else null
    // "À noite" só marca hora junto de um dia: "aula da noite" é nome.
    if (period == null || !dated && r.t(i) != "a") return null
    return When(i + 2, minute = when (period) { "manha" -> 540; "tarde" -> 900; else -> 1200 })
}
