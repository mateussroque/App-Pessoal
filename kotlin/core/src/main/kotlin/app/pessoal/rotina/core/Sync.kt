package app.pessoal.rotina.core

import java.time.Instant
import java.util.UUID
import kotlinx.serialization.Serializable

// Mesmas regras de Core/Sources/RotinaCore/Sync.swift. Caso em comum: Core/Tests/RotinaCoreTests/sincronia.json.

/**
 * O que um aparelho deixa na pasta para os outros lerem. Cada um escreve só o próprio arquivo, então dois nunca brigam pelo mesmo.
 * [marks]: quando cada parte dos dados mudou pela última vez e em qual aparelho. Uma marca sem a parte significa que ela foi apagada.
 */
@Serializable
data class SyncFile(val device: String, val name: String, val data: AppData, val marks: Map<String, String> = emptyMap())

fun SyncFile.toJson(): String = json.encodeToString(SyncFile.serializer(), this)
fun syncFileFromJson(text: String): SyncFile = json.decodeFromString(SyncFile.serializer(), text)

/**
 * Os dados em partes independentes, para juntar mudanças feitas em aparelhos diferentes: marcar o almoço num e beber água no outro.
 * Ficam de fora o que é de cada aparelho: timer em andamento, avisos, mão usada e quem pode interromper.
 */
private fun AppData.parts(days: Map<DayKey, DayLog> = this.days): Map<String, Any> = buildMap {
    if (onboarded) put("pronto", true)
    put("acordar", settings.wakeMinute); put("dormir", settings.sleepMinute); put("meta", settings.waterGoalMl)
    put("copo", settings.cupMl); put("intervalo", settings.waterEveryMinutes); put("descanso", settings.restSeconds)
    blocks.forEach { put("bloco:${it.id.key}", it) }
    tasks.forEach { t ->
        // A anotação e cada item à parte: marcar o leite num aparelho e o pão no outro vale para os dois.
        // Também protege do app antigo, que não conhece esses campos e os perderia ao mexer na tarefa.
        val items = t.items.orEmpty()
        put("tarefa:${t.id.key}", t.copy(note = null, items = null))
        t.note?.let { put("nota:${t.id.key}", it) }
        if (items.isNotEmpty()) put("itens:${t.id.key}", items.map { it.id })
        items.forEach {
            put("item:${t.id.key}:${it.id.key}", it.text)
            if (it.done) put("marcado:${t.id.key}:${it.id.key}", true)
        }
    }
    activities.forEach { put("atividade:${it.id}", it) }
    goals.forEach { (id, v) -> put("objetivo:$id", v) }
    days.forEach { (day, log) ->
        // A ordem do plano não importa: sem isto, dois aparelhos ficariam trocando a mesma lista.
        put("dia:$day:plano", log.plannedIDs.toSet() to log.waterGoalMl)
        if (log.off) put("dia:$day:folga", true)
        log.removed.forEach { put("dia:$day:fora:${it.key}", true) }
        if (log.note.isNotEmpty()) put("dia:$day:nota", log.note)
        log.status.forEach { put("dia:$day:feito:${it.key.key}", it.value) }
        log.stepsDone.forEach { put("dia:$day:passos:${it.key.key}", it.value) }
        log.snoozes.forEach { put("dia:$day:adiado:${it.key.key}", it.value) }
        log.moves.forEach { put("dia:$day:mudou:${it.key.key}", it.value) }
        log.loads.forEach { put("dia:$day:carga:${it.key}", it.value) }
        log.water.forEach { put("dia:$day:agua:${it.at.toEpochMilli()}", it) }
        log.sessions.forEach { put("dia:$day:sessao:${it.at.toEpochMilli()}", it) }
    }
}

private val UUID.key get() = toString().uppercase()

/** Monta os dados de volta. O que é só deste aparelho, e a ordem das listas, vem de [mine]. */
@Suppress("UNCHECKED_CAST")
private fun build(parts: Map<String, Any>, mine: AppData): AppData {
    fun <T> list(prefix: String) = parts.filterKeys { it.startsWith("$prefix:") }.values.map { it as T }
    fun int(key: String, old: Int) = parts[key] as? Int ?: old
    val blockOrder = mine.blocks.withIndex().associate { it.value.id to it.index }
    val taskOrder = mine.tasks.withIndex().associate { it.value.id to it.index }
    val activityOrder = mine.activities.withIndex().associate { it.value.id to it.index }
    val items = parts.filterKeys { it.startsWith("item:") }.entries.groupBy({ it.key.split(":")[1] }) { (key, text) ->
        TaskItem(UUID.fromString(key.split(":")[2]), text as String, done = "marcado:" + key.removePrefix("item:") in parts)
    }
    val days = mutableMapOf<DayKey, DayLog>()
    for ((key, value) in parts) {
        val path = key.split(":", limit = 4)
        if (path[0] != "dia") continue
        val log = days[path[1]] ?: DayLog()
        fun id() = UUID.fromString(path[3])
        days[path[1]] = when (path[2]) {
            "plano" -> (value as Pair<Set<UUID>, Int>).let { (ids, goal) ->
                val order = mine.days[path[1]]?.plannedIDs.orEmpty().withIndex().associate { it.value to it.index }
                log.copy(plannedIDs = ids.sortedWith(compareBy({ order[it] ?: Int.MAX_VALUE }, { it.key })), waterGoalMl = goal)
            }
            "folga" -> log.copy(off = true)
            "fora" -> log.copy(removed = log.removed + id())
            "nota" -> log.copy(note = value as String)
            "feito" -> log.copy(status = log.status + (id() to value as BlockStatus))
            "passos" -> log.copy(stepsDone = log.stepsDone + (id() to value as Set<Int>))
            "adiado" -> log.copy(snoozes = log.snoozes + (id() to value as Instant))
            "mudou" -> log.copy(moves = log.moves + (id() to value as Int))
            "carga" -> log.copy(loads = log.loads + (path[3] to value as Int))
            "agua" -> log.copy(water = log.water + value as WaterEntry)
            "sessao" -> log.copy(sessions = log.sessions + value as SessionRecord)
            else -> log
        }
    }
    return mine.copy(
        onboarded = "pronto" in parts,
        settings = mine.settings.copy(
            wakeMinute = int("acordar", mine.settings.wakeMinute), sleepMinute = int("dormir", mine.settings.sleepMinute),
            waterGoalMl = int("meta", mine.settings.waterGoalMl), cupMl = int("copo", mine.settings.cupMl),
            waterEveryMinutes = int("intervalo", mine.settings.waterEveryMinutes), restSeconds = int("descanso", mine.settings.restSeconds),
        ),
        blocks = list<RoutineBlock>("bloco").sortedWith(compareBy({ blockOrder[it.id] ?: Int.MAX_VALUE }, { DayClock.order(it.startMinute) }, { it.id.key })),
        tasks = list<WorkTask>("tarefa").map { t ->
            // Item criado em outro aparelho ao mesmo tempo que um daqui: fica no fim.
            val order = (parts["itens:${t.id.key}"] as? List<UUID>).orEmpty().withIndex().associate { it.value to it.index }
            t.copy(note = parts["nota:${t.id.key}"] as String?, items = items[t.id.key]?.sortedWith(compareBy({ order[it.id] ?: Int.MAX_VALUE }, { it.id.key })))
        }.sortedWith(compareBy({ taskOrder[it.id] ?: Int.MAX_VALUE }, { it.createdAt }, { it.id.key })),
        activities = list<Category>("atividade").sortedWith(compareBy({ activityOrder[it.id] ?: Int.MAX_VALUE }, { it.id })),
        goals = parts.filterKeys { it.startsWith("objetivo:") }.map { (k, v) -> k.removePrefix("objetivo:") to v as Int }.toMap(),
        days = days.mapValues { (_, d) -> d.copy(water = d.water.sortedBy { it.at }, sessions = d.sessions.sortedBy { it.at }) },
    )
}

/** Marca o que mudou de [old] para [new]. O relógio de um aparelho pode estar atrasado: a marca nova sempre passa a que ele já conhecia. */
fun mark(old: AppData, new: AppData, marks: Map<String, String>, device: String, now: Instant): Map<String, String> {
    // Só os dias mexidos: o histórico inteiro não precisa ser comparado a cada toque.
    val touched = (old.days.keys + new.days.keys).filter { old.days[it] != new.days[it] }.toSet()
    val a = old.parts(old.days.filterKeys { it in touched })
    val b = new.parts(new.days.filterKeys { it in touched })
    val changed = (a.keys + b.keys).filter { a[it] != b[it] }
    return if (changed.isEmpty()) marks else marks + changed.associateWith { key ->
        val known = marks[key]?.substringBefore("-")?.toLongOrNull() ?: 0
        "${maxOf(now.toEpochMilli(), known + 1)}-$device"
    }
}

/** Tudo o que este aparelho tem, com a marca de agora: é ele que começa a sincronização. */
fun markAll(data: AppData, device: String, now: Instant): Map<String, String> = data.parts().keys.associateWith { "${now.toEpochMilli()}-$device" }

/** Junta duas cópias. Em cada parte vale a mudança mais recente. A ordem em que os aparelhos se leem não muda o resultado. */
fun merge(mine: SyncFile, theirs: SyncFile): SyncFile {
    val a = mine.data.parts()
    val b = theirs.data.parts()
    val marks = mine.marks.toMutableMap()
    val parts = a.toMutableMap()
    for (key in b.keys + theirs.marks.keys) {
        val ours = mine.marks[key].orEmpty()
        val other = theirs.marks[key].orEmpty()
        if (other > ours) {
            marks[key] = other
            b[key]?.let { parts[key] = it } ?: parts.remove(key)
        // Mesma marca e só o outro tem a parte: uma versão antiga do app leu a marca sem conhecer a parte.
        } else if (ours == other && key !in a) b[key]?.let { parts[key] = it }
    }
    return if (parts == a && marks == mine.marks) mine else mine.copy(data = if (parts == a) mine.data else build(parts, mine.data), marks = marks)
}

/**
 * Este aparelho entra numa sincronização que já existe. Com [keep], o que só ele tem vai junto; o que tem o mesmo nome fica como está na pasta.
 * Sem [keep], fica igual aos outros.
 */
fun join(mine: SyncFile, folder: SyncFile, keep: Boolean, now: Instant): SyncFile {
    if (!keep) return mine.copy(data = build(folder.data.parts(), mine.data), marks = folder.marks)
    val names = folder.data.blocks.map { it.title.lowercase() }.toSet()
    val own = mine.data.copy(blocks = mine.data.blocks.filter { it.title.lowercase() !in names })
    val both = merge(mine.copy(data = own, marks = emptyMap()), folder)
    return both.copy(marks = both.marks + (own.parts().keys - folder.marks.keys).associateWith { "${now.toEpochMilli()}-${mine.device}" })
}

/** Quando começou a rotina que está neste arquivo. Arquivos da mesma sincronização têm a mesma origem. null = ainda não há rotina. */
val SyncFile.origin: String? get() = marks["pronto"].takeIf { data.onboarded }

/** A rotina que já está na pasta: a que começou primeiro. null = nenhuma. */
fun folderRoutine(files: List<SyncFile>): SyncFile? {
    val first = files.mapNotNull { it.origin }.minOrNull() ?: return null
    return files.filter { it.origin == first }.reduce(::merge)
}

/**
 * O que este aparelho deve ter depois de ler a pasta. Se dois começaram separados, sem ver o arquivo um do outro, quem começou depois
 * se junta ao primeiro, sem repetir o que tem o mesmo nome; o primeiro espera. [others] pode trazer o arquivo deste próprio aparelho.
 */
fun settle(mine: SyncFile, others: List<SyncFile>, now: Instant): SyncFile {
    val first = others.mapNotNull { it.origin }.minOrNull()
    val own = mine.origin
    return if (first != null && (own == null || first < own)) join(mine, folderRoutine(others)!!, keep = true, now)
    else others.filter { it.origin == own }.fold(mine, ::merge)
}

/** Aplica em [this] só o que mudou de [before] para [after]: o que outro aparelho trouxe enquanto a pessoa editava fica. */
fun AppData.replay(before: AppData, after: AppData): AppData {
    if (this == before) return after
    val a = before.parts()
    val b = after.parts()
    val changed = (a.keys + b.keys).filter { a[it] != b[it] }.toSet()
    return build(parts() - changed + b.filterKeys { it in changed }, this)
}

/** Esquece marcas antigas de dias passados: depois de quatro meses, todos os aparelhos já leram. */
fun prune(marks: Map<String, String>, today: DayKey, clock: DayClock): Map<String, String> {
    val limit = "dia:" + clock.adding(-120, today)
    return if (marks.keys.none { it.startsWith("dia:") && it < limit }) marks else marks.filterKeys { !it.startsWith("dia:") || it >= limit }
}

/** O que este aparelho guarda sobre a sincronização. */
@Serializable
data class SyncState(val device: String, val folder: String, val marks: Map<String, String>)

fun SyncState.toJson(): String = json.encodeToString(SyncState.serializer(), this)
fun syncStateFromJson(text: String): SyncState = json.decodeFromString(SyncState.serializer(), text)
