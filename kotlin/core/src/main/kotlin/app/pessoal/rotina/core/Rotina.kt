package app.pessoal.rotina.core

// Mesmas regras de Core/Sources/RotinaCore/Fala.swift.

/** Um trecho da fala: um nome e o que foi dito sobre ele. */
private class Part(val then: Boolean, val opens: Boolean) {
    var lexeme: Lexeme? = null
    var other: Lexeme? = null
    var first = -1; var last = -1
    var times = mutableListOf<Piece.Time>()
    var timeFirst = false
    var days: Piece.Days? = null
    var daysFirst = false
    var length: Int? = null
    var period: String? = null
    var near: Piece.Near? = null
    var water = false
    var from = -1; var to = -1

    val named get() = lexeme != null || first >= 0
    val told get() = times.isNotEmpty() || length != null || near != null || period != null || days != null && !daysFirst
    fun word(p: Piece) { if (first < 0) first = p.from; last = p.to }
}

private class Item(val title: String, val lexeme: Lexeme?, val then: Boolean) {
    /** Cada horário com os próprios dias, se foram ditos: "segunda às 7 e quarta às 8". */
    val slots = mutableListOf<Pair<Piece.Time, Set<Int>?>>()
    var days: Set<Int>? = null
    var guessDays = false
    var length: Int? = null
    var period: String? = null
    var near: Piece.Near? = null
    var end: SaidTime? = null
    val topic get() = lexeme?.topic ?: "Pessoal"
}

/** Entende uma rotina contada em português. [settings] dá os palpites para o que faltar. */
fun hearRoutine(text: String, settings: Settings = Settings()): Spoken {
    val reader = Reader(text)
    val parts = split(reader)
    var goal: Int? = null; var cup: Int? = null; var cups: Int? = null
    reader.pieces().filterIsInstance<Piece.Water>().forEach { goal = it.goal ?: goal; cup = it.cup ?: cup; cups = it.cups ?: cups }
    if (goal == null) goal = cups?.let { it * (cup ?: settings.cupMl) }

    val items = mutableListOf<Item>()
    val missed = mutableListOf<String>()
    var wake: SaidTime? = null; var sleep: SaidTime? = null
    var sentence: Set<Int>? = null
    var waiting = mutableListOf<Piece.Time>()
    var named = false; var restDay = false
    parts.forEach { p ->
        if (p.opens) { if (named) sentence = null; named = false }
        val last = items.lastOrNull()
        val said = p.days?.days
        if (!p.named) {
            when {
                p.times.isNotEmpty() -> if (last != null) p.times.forEach { t -> if (t.start == null) last.end = t.end else last.slots += t to said } else waiting = p.times
                said != null -> if (last != null && last.days == null && named) { last.days = said; last.guessDays = p.days!!.guess } else sentence = said
            }
            if (p.length != null && last?.length == null) last?.length = p.length
            if (p.near != null && last?.near == null && last?.slots?.isEmpty() == true) last.near = p.near
            if (p.period != null && last?.period == null) last?.period = p.period
            return@forEach
        }
        if (said != null && p.daysFirst && !named) sentence = said
        val first = !named
        named = true
        val times = p.times.ifEmpty { waiting }
        val clock = times.firstOrNull()?.let { it.start ?: it.end }
        // "Tomo um café às 16h" não é o café da manhã.
        if (p.lexeme?.title == "Café da manhã" && p.lexeme?.said?.size == 1 && clock != null && (clock.hour in 13..23 || clock.period == "tarde")) p.lexeme = Reader.SNACK
        val l = p.lexeme
        when (l?.kind) {
            Kind.WAKE -> if (clock != null && (wake == null || restDay)) {
                // O app tem um horário só: o dos dias de semana vale mais que o do sábado.
                wake = clock; restDay = (said ?: sentence)?.let { it.isNotEmpty() && it.all { d -> d == 1 || d == 7 } } ?: false
            }
            Kind.SLEEP -> { if (sleep == null) sleep = clock }
            Kind.SKIP -> Unit
            Kind.END -> (items.lastOrNull { p.other != null && it.topic == p.other!!.topic } ?: last)?.end = clock ?: last?.end
            else -> {
                // O nome sozinho de algo conhecido vale: vira palpite. Uma palavra solta, não.
                if (l == null && !p.told && times.isEmpty()) { if (!p.water) missed += reader.original(p.from, p.to); return@forEach }
                val item = Item(title(reader, p), l, p.then)
                times.forEach { if (it.start == null) item.end = it.end else item.slots += it to null }
                item.days = said ?: sentence?.takeIf { first || it.size >= 5 || it == setOf(1, 7) }
                item.guessDays = p.days?.guess ?: false
                item.length = p.length; item.period = p.period; item.near = p.near
                items += item
            }
        }
        waiting = mutableListOf()
    }

    val wakeAt = wake?.let { w -> (if (w.exact || w.period != null) minutes(w) else w.hour * 60 + w.minute).takeIf { it >= DayClock.CUTOFF_MINUTE } }
    val sleepAt = sleep?.let { s -> if (s.exact || s.period != null) minutes(s) else if (s.hour in 7..11) s.hour * 60 + 720 + s.minute else s.hour % 12 * 60 + s.minute }
    val placed = Placer(items, suggestions(wakeAt ?: settings.wakeMinute, sleepAt ?: settings.sleepMinute), wakeAt ?: settings.wakeMinute, sleepAt ?: settings.sleepMinute)
    fun open(test: (Item) -> Boolean) = items.groupBy { it.title }.filterValues { it.all(test) }.keys
    return Spoken(wakeAt, sleepAt, goal, cup, placed.blocks(), placed.guessed.distinct(), missed,
        openDays = open { it.days == null && it.slots.all { s -> s.second == null } },
        openStart = open { it.slots.isEmpty() && it.near == null && it.period == null && !it.then },
        openLength = open { it.length == null && it.end == null && it.slots.all { s -> s.first.end == null } })
}

/** Quebra a fala em trechos. Quem fala não dita vírgulas, então um nome novo depois de um horário também separa. */
private fun split(reader: Reader): List<Part> {
    val out = mutableListOf<Part>()
    var p = Part(then = false, opens = true)
    fun open(then: Boolean = false, hard: Boolean = false) { out += p; p = Part(then, hard) }
    val pieces = reader.pieces()
    pieces.forEachIndexed { i, piece ->
        if (piece is Piece.Stop) {
            // "e depois" é uma separação só.
            if (p.from < 0) p = Part(p.then || piece.then, p.opens || piece.hard) else open(piece.then, piece.hard)
            return@forEachIndexed
        }
        when (piece) {
            is Piece.Name -> when {
                p.lexeme == null && !(p.first >= 0 && p.told) -> { p.lexeme = piece.lexeme; p.first = -1; p.last = -1 }
                p.lexeme != null && !p.told -> if (p.lexeme!!.kind == Kind.END) p.other = piece.lexeme else p.word(piece)
                else -> { open(); p.lexeme = piece.lexeme }
            }
            is Piece.Word -> when {
                !p.named || !p.told || p.lexeme == null && p.timeFirst || p.last == piece.from -> p.word(piece)
                // Palavra solta depois do horário só vira outra atividade se tiver o próprio horário.
                pieces.drop(i + 1).takeWhile { it !is Piece.Stop && it !is Piece.Name }.any { it is Piece.Time || it is Piece.Near } -> { open(); p.word(piece) }
            }
            is Piece.Time -> {
                if (p.times.isNotEmpty() && p.timeFirst && p.named) open()
                if (!p.named && p.times.isEmpty()) p.timeFirst = true
                p.times += piece
            }
            is Piece.Days -> {
                if (p.days != null) open()
                p.daysFirst = !p.named; p.days = piece
            }
            is Piece.Near -> { if (p.named && (p.near != null || p.times.isNotEmpty())) open(); p.near = piece }
            is Piece.Length -> {
                // "Das 9 às 18 com uma hora de almoço": a duração é do que vem depois.
                if (p.named && p.times.any { it.end != null } && pieces.getOrNull(i + 1) is Piece.Name) open()
                if (p.length == null) p.length = piece.minutes
            }
            is Piece.Period -> if (p.period == null) p.period = piece.name
            is Piece.Water -> p.water = true
            is Piece.Stop -> Unit
        }
        if (p.from < 0) p.from = piece.from
        p.to = piece.to
    }
    out += p
    return out.filter { it.from >= 0 }
}

private fun title(reader: Reader, p: Part): String {
    val l = p.lexeme
    val words = if (p.first >= 0) reader.original(p.first, p.last) else ""
    val name = when {
        l == null -> words
        l.kind == Kind.FIXED || words.isEmpty() -> l.title
        l.kind == Kind.OBJECT -> words
        else -> reader.original(p.from.let { f -> (f until p.to).first { reader.t(it) == l.said[0] } }, p.last)
    }
    return name.replaceFirstChar { it.uppercaseChar() }.take(40)
}

internal fun minutes(t: SaidTime): Int {
    val h = when (t.period) {
        "tarde" -> if (t.hour < 12) t.hour + 12 else t.hour
        "noite" -> if (t.hour in 5..11) t.hour + 12 else if (t.hour == 12) 0 else t.hour
        "madrugada", "manha" -> if (t.hour == 12) 0 else t.hour
        else -> t.hour
    }
    return h * 60 + t.minute
}

/** Dá dia e hora a cada item, tirando as dúvidas pelo tipo da atividade e pela ordem em que a pessoa contou. */
private class Placer(val items: List<Item>, val hints: List<RoutineBlock>, val wake: Int, val sleep: Int) {
    val guessed = mutableListOf<String>()
    private val placed = mutableMapOf<Item, List<RoutineBlock>>()

    private fun hint(topic: String) = hints.find { it.title == topic }

    fun blocks(): List<RoutineBlock> {
        var cursor = -1; var before: Set<Int>? = null
        // Primeiro os que têm horário: os outros podem depender deles ("depois do trabalho").
        items.forEach { item ->
            if (item.slots.isEmpty()) return@forEach
            placed[item] = item.slots.mapIndexed { i, (time, days) ->
                val on = days ?: item.days
                // Outro dia, outra ordem: "na terça às 10" não vem depois do que foi dito da segunda.
                val fresh = on != null && before != null && on != before && (on.none { it in before!! } || (time.start?.hour ?: 0) >= 10)
                before = on
                val (start, minutes) = span(item, time, if (i == 0) item.end else null, if (fresh) -1 else cursor)
                cursor = DayClock.order(start)
                block(item, start, minutes, on)
            }
        }
        items.forEachIndexed { i, item -> if (item.slots.isEmpty()) placed[item] = listOf(guess(item, items.getOrNull(i - 1))) }
        return join(items.flatMap { placed[it].orEmpty() })
    }

    private fun span(item: Item, time: Piece.Time, end: SaidTime?, cursor: Int): Pair<Int, Int> {
        val from = time.start!!; val to = time.end ?: end
        var start = -1
        // "Das oito às dez da noite": o "da noite" vale para os dois.
        if (to?.period != null && from.period == null && !from.exact) {
            val same = minutes(SaidTime(from.hour, from.minute, to.period, false))
            if (DayClock.order(same) < DayClock.order(minutes(to))) start = same
        }
        if (start < 0) start = pick(item, from, cursor)
        if (to == null) return start to (item.length ?: length(item))
        var stop = minutes(to)
        if (to.period == null && !to.exact) stop = listOf(to.hour % 12 * 60 + to.minute, to.hour % 12 * 60 + 720 + to.minute).minBy { (it - start - 1 + 1440) % 1440 }
        return start to ((stop - start + 1440) % 1440).coerceAtLeast(5)
    }

    private fun pick(item: Item, t: SaidTime, cursor: Int): Int {
        if (t.exact || t.period != null) return minutes(t)
        val am = t.hour % 12 * 60 + t.minute; val pm = am + 720
        if (item.period == "manha") return am
        if (t.hour == 12) return if (item.topic == "Jantar") am else pm
        return when (item.topic) {
            "Café da manhã" -> am
            "Almoço" -> if (t.hour >= 10) am else pm
            "Lanche" -> if (t.hour < 8) pm else am
            "Jantar" -> pm
            "Trabalho" -> if (t.hour >= 5) am else pm
            else -> if (t.hour < 5 || am < cursor && pm > cursor || item.period in setOf("noite", "tarde")) pm else am
        }
    }

    private fun length(item: Item): Int = item.length ?: hint(item.topic)?.durationMinutes ?: 30

    private fun guess(item: Item, before: Item?): RoutineBlock {
        val near = item.near
        val minutes = length(item)
        val anchor: Pair<Int, Int>? = when {
            near == null -> if (item.then) before?.let { placed[it]?.firstOrNull() }?.let { it.startMinute to it.endMinute } else null
            near.lexeme.kind == Kind.WAKE -> wake to wake
            near.lexeme.kind == Kind.SLEEP -> sleep to sleep
            else -> (items.firstOrNull { it !== item && it.topic == near.lexeme.topic && (it.title == near.lexeme.title || near.lexeme.kind != Kind.FIXED || near.lexeme.title == "Casa cheguei") }?.let { placed[it]?.firstOrNull() } ?: hint(near.lexeme.topic))
                ?.let { it.startMinute to it.endMinute }
        }
        val start = when {
            anchor != null -> when (near?.side ?: 1) { -1 -> anchor.first - minutes; 0 -> if (near!!.lexeme.kind == Kind.SKIP) anchor.second else anchor.first; else -> anchor.second }
            else -> {
                val usual = hint(item.topic)?.startMinute ?: 1140
                val range = when (item.period) { "manha" -> 300..719; "tarde" -> 720..1079; "noite" -> 1080..1439; "madrugada" -> 0..299; else -> 0..1439 }
                if (usual in range) usual else when (item.period) { "manha" -> 420; "tarde" -> 840; "noite" -> 1200; else -> 240 }
            }
        }
        if (anchor == null) guessed += item.title
        return block(item, (start + 1440) % 1440, item.end?.let { e -> span(item, Piece.Time(0, 0, SaidTime(start / 60, start % 60, null, true), e), null, -1).second } ?: minutes, item.days)
    }

    private fun block(item: Item, start: Int, minutes: Int, days: Set<Int>?): RoutineBlock {
        val hint = hint(item.topic)
        val usual = when {
            item.topic in setOf("Trabalho", "Estudo", "Treino", "Deslocamento") -> Reader.WORKDAYS
            item.title == item.topic -> hint?.weekdays ?: Reader.ALL
            else -> Reader.ALL
        }
        if (days == null && usual != Reader.ALL || item.guessDays) guessed += item.title
        return RoutineBlock(title = item.title, category = hint?.category ?: Category.PESSOAL, weekdays = days ?: usual, startMinute = start, durationMinutes = minutes, reminderLead = hint?.reminderLead ?: 5)
    }

    /** O mesmo no mesmo horário em dias diferentes é um bloco só. */
    private fun join(list: List<RoutineBlock>): List<RoutineBlock> = list.fold(emptyList()) { out, b ->
        val i = out.indexOfFirst { it.title == b.title && it.startMinute == b.startMinute && it.durationMinutes == b.durationMinutes }
        if (i < 0) out + b else out.toMutableList().also { it[i] = it[i].copy(weekdays = it[i].weekdays + b.weekdays) }
    }
}

/** Mudando a rotina que já existe: o que a pessoa não disse fica como estava, em vez de virar palpite. */
fun Spoken.over(mine: List<RoutineBlock>): Spoken {
    val old = mine.groupBy { it.title.lowercase() }
    val new = blocks.groupBy { it.title.lowercase() }
    return copy(blocks = blocks.map { b ->
        val key = b.title.lowercase()
        val before = old[key] ?: return@map b
        val same = new.getValue(key).let { if (it.size == before.size) before[it.indexOf(b)] else before.first() }
        b.copy(
            weekdays = if (b.title !in openDays) b.weekdays else if (new.getValue(key).size == before.size) same.weekdays else before.flatMap { it.weekdays }.toSet(),
            startMinute = if (b.title in openStart) same.startMinute else b.startMinute,
            durationMinutes = if (b.title in openLength) same.durationMinutes else b.durationMinutes,
        )
    }, guessed = guessed.filter { it.lowercase() !in old })
}

/**
 * Leva o que foi dito para a conversa. Na primeira vez, só entra o que a pessoa contou.
 * Depois, o que ela citou é trocado, com o mesmo bloco de antes, e o resto da rotina continua como estava.
 */
fun List<StarterTopic>.hearing(s: Spoken, review: Boolean): List<StarterTopic> {
    if (s.blocks.isEmpty()) return this
    // Se a pessoa mudou o nome ou a cor de "Casa", a fala usa a dela.
    val own = flatMap { it.blocks }.associate { it.category.id to it.category }
    val said = s.blocks.map { it.copy(category = own[it.category.id] ?: it.category) }.groupBy { it.title.lowercase() }
    val known = map { t ->
        val new = said[t.title.lowercase()] ?: return@map if (review) t else t.copy(chosen = false)
        t.copy(chosen = true, blocks = new.mapIndexed { i, b ->
            t.blocks.getOrNull(i)?.copy(weekdays = b.weekdays, startMinute = b.startMinute, durationMinutes = b.durationMinutes)
                ?: b.copy(title = t.title, category = t.blocks.first().category)
        })
    }
    val names = map { it.title.lowercase() }.toSet()
    return known + said.filter { it.key !in names }.map { (_, list) -> StarterTopic(list.first().title, list, true) }
}

/** O texto que vai se formando enquanto a pessoa fala. Alguns aparelhos recomeçam do zero depois de uma pausa: o que já foi dito fica. */
class Dictation(private var kept: String = "") {
    private var live = ""
    val text get() = listOf(kept.trim(), live.trim()).filter { it.isNotEmpty() }.joinToString(" ")

    fun hear(now: String): String {
        if (now.length * 2 < live.length) keep()
        live = now
        return text
    }

    fun keep() { kept = text; live = "" }
}

/** "Todo dia", "Seg a sex", "Seg, qua e sex". */
fun weekdaysText(days: Set<Int>): String {
    val names = listOf("dom", "seg", "ter", "qua", "qui", "sex", "sáb")
    if (days.size == 7) return "Todo dia"
    if (days == (2..6).toSet()) return "Seg a sex"
    val list = listOf(2, 3, 4, 5, 6, 7, 1).filter { it in days }.map { names[it - 1] }
    return (list.dropLast(1).joinToString(", ") + (if (list.size > 1) " e " else "") + (list.lastOrNull() ?: "")).replaceFirstChar { it.uppercaseChar() }
}
