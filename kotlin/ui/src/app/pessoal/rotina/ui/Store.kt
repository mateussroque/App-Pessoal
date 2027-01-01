package app.pessoal.rotina.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.pessoal.rotina.core.AppData
import app.pessoal.rotina.core.BlockStatus
import app.pessoal.rotina.core.DayClock
import app.pessoal.rotina.core.DayKey
import app.pessoal.rotina.core.RoutineBlock
import app.pessoal.rotina.core.appDataFromJson
import app.pessoal.rotina.core.addWater
import app.pessoal.rotina.core.advanceSteps
import app.pessoal.rotina.core.closeForgottenSession
import app.pessoal.rotina.core.endSession
import app.pessoal.rotina.core.extendSession
import app.pessoal.rotina.core.litros
import app.pessoal.rotina.core.log
import app.pessoal.rotina.core.refreshPlan
import app.pessoal.rotina.core.setStatus
import app.pessoal.rotina.core.setTask
import app.pessoal.rotina.core.startBreak
import app.pessoal.rotina.core.startRest
import app.pessoal.rotina.core.startSession
import app.pessoal.rotina.core.toJson
import app.pessoal.rotina.core.togglePause
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

/** O que acontece fora das telas depois de cada mudança: avisos, notificação fixa e widgets. */
interface Effects {
    /** Antes de mudar: entrega o que já venceu, com os dados de antes. */
    fun deliver(data: AppData, clock: DayClock, now: Instant)
    /** Depois de mudar: atualiza tudo e marca o próximo despertador. */
    fun sync(data: AppData, clock: DayClock, now: Instant)
}

enum class SessionAction { TOGGLE_PAUSE, RESUME, FINISH, EXTEND, REST, BREAK }

/** Única fonte de verdade. Toda mudança passa por [apply], que salva e atualiza o resto. Só na thread principal. */
class Store(val file: File, private val effects: Effects, private val now: () -> Instant = { Instant.now() }) {
    var data by mutableStateOf(AppData())
        private set
    var problem by mutableStateOf<String?>(null)
        private set

    /** Cada mudança, para a sincronização saber o que mudou e quando. */
    var onChange: ((old: AppData, new: AppData, now: Instant) -> Unit)? = null

    val clock: DayClock get() = DayClock()
    val today: DayKey get() = clock.key(now())
    /** Precisão de milésimo, a mesma do arquivo. */
    fun time(): Instant = now().truncatedTo(ChronoUnit.MILLIS)

    init {
        if (file.exists()) try {
            data = appDataFromJson(file.readText())
        } catch (_: Exception) {
            // Nunca sobrescreve o que não conseguiu ler.
            file.copyTo(File(file.parentFile, "rotina-ilegivel-${now().epochSecond}.json"), overwrite = true)
            problem = "Não consegui ler seus dados salvos. Guardei o arquivo. Em Resumo › Backup, volte para um dia anterior ou restaure um backup."
        }
    }

    fun apply(change: AppData.(Instant, DayClock) -> AppData) {
        val now = time()
        val clock = clock
        effects.deliver(data, clock, now)
        val next = data.closeForgottenSession(now, clock).advanceSteps(now, clock).change(now, clock).refreshPlan(now, clock)
        if (next != data) {
            val old = data
            data = next
            save()
            onChange?.invoke(old, next, now)
        }
        effects.sync(data, clock, now)
    }

    /** Refaz tudo a partir do estado atual (ao abrir o app, ao acordar…). */
    fun refresh() = apply { _, _ -> this }

    private fun save() {
        keepCopy()
        try {
            file.parentFile?.mkdirs()
            val temp = File(file.path + ".novo")
            temp.writeText(data.toJson())
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            problem = null
        } catch (e: Exception) {
            problem = "Não consegui salvar: ${e.message}"
        }
    }

    private val copiesFolder = File(file.parentFile, file.nameWithoutExtension + "-copias")
    private fun copyFile(day: DayKey) = File(copiesFolder, "$day.json")

    /** Na primeira mudança de cada dia, guarda como o último dia usado terminou. Ficam os 7 mais recentes. */
    private fun keepCopy() {
        if (problem != null || !file.exists()) return
        val day = clock.key(Instant.ofEpochMilli(file.lastModified()))
        if (day >= today || copyFile(day).exists()) return
        runCatching {
            file.copyTo(copyFile(day))
            copies().drop(7).forEach { copyFile(it).delete() }
        }
    }

    /** Dias com cópia, do mais novo ao mais antigo. */
    fun copies(): List<DayKey> = copiesFolder.list().orEmpty().filter { it.endsWith(".json") }.map { it.removeSuffix(".json") }.sortedDescending()

    fun copy(day: DayKey): String = runCatching { copyFile(day).readText() }.getOrDefault("")

    fun restore(json: String): Boolean {
        val backup = try { appDataFromJson(json) } catch (_: Exception) { return false }
        apply { _, _ -> backup }
        return true
    }

    // Ações usadas também pelos avisos, widgets e atalhos.

    fun water(ml: Int? = null): String {
        apply { now, clock -> addWater(ml ?: settings.cupMl, now, clock) }
        val drunk = data.log(today).waterMl
        val goal = data.settings.waterGoalMl
        return if (drunk >= goal) "Meta batida: ${litros(drunk)} hoje." else "Anotado. ${litros(drunk)} de ${litros(goal)}."
    }

    /** [started] identifica a sessão do aviso: se já for outra, não mexe nela. */
    fun session(action: SessionAction, started: Instant? = null): Boolean {
        if (data.session == null || started != null && data.session?.startedAt != started) return false
        apply { now, clock ->
            when (action) {
                SessionAction.TOGGLE_PAUSE -> togglePause(now)
                SessionAction.RESUME -> if (session?.isPaused == true) togglePause(now) else this
                SessionAction.FINISH -> endSession(true, now, clock)
                SessionAction.EXTEND -> extendSession(5, now)
                SessionAction.REST -> startRest(settings.restSeconds, now)
                SessionAction.BREAK -> startBreak(now)
            }
        }
        return true
    }

    fun start(block: RoutineBlock) = apply { now, clock ->
        if (session?.blockID == block.id) this else startSession(block, now, clock)
    }

    fun complete(id: UUID, status: BlockStatus = BlockStatus.DONE, day: DayKey = today) = apply { now, clock ->
        val s = session
        when {
            tasks.any { it.id == id } -> setTask(id, true, now, clock)
            status == BlockStatus.DONE && s?.blockID == id && clock.key(s.startedAt) == day ->
                endSession(true, now, clock).setStatus(id, BlockStatus.DONE, day) // marcar vale também no meio de um período longo
            else -> setStatus(id, status, day)
        }
    }
}
