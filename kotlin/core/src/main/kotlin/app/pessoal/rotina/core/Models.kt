@file:UseSerializers(UuidSerializer::class, DateSerializer::class)

package app.pessoal.rotina.core

import java.time.Instant
import java.util.UUID
import kotlinx.serialization.Required
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.builtins.SetSerializer
import kotlinx.serialization.builtins.serializer

const val APP_NAME = "Prumo"

@Serializable
enum class Category(val label: String) {
    @SerialName("estudo") ESTUDO("Estudo"),
    @SerialName("treino") TREINO("Treino"),
    @SerialName("trabalho") TRABALHO("Trabalho"),
    @SerialName("refeicao") REFEICAO("Refeição"),
    @SerialName("pessoal") PESSOAL("Pessoal");

    /** Refeições são só check; o resto pode virar sessão com timer. */
    val hasTimer: Boolean get() = this != REFEICAO
}

@Serializable
enum class BlockStatus(val points: Double) {
    @SerialName("done") DONE(1.0),
    @SerialName("offPlan") OFF_PLAN(0.5),
    @SerialName("skipped") SKIPPED(0.0),
}

@Serializable
data class RoutineBlock(
    val id: UUID = UUID.randomUUID(),
    val title: String,
    val category: Category,
    /** 1 = domingo … 7 = sábado. */
    val weekdays: Set<Int> = (1..7).toSet(),
    val startMinute: Int,
    val durationMinutes: Int,
    /** Minutos de antecedência do lembrete; null = sem lembrete. Sem valor padrão aqui: no arquivo, a falta dele significa null. */
    val reminderLead: Int? = null,
    val steps: List<String> = emptyList(),
    val isActive: Boolean = true,
    /** Um bloco criado depois do próprio horário só começa a valer na próxima ocorrência. */
    val createdAt: Instant? = null,
)

@Serializable
data class WorkTask(
    val id: UUID = UUID.randomUUID(),
    val title: String,
    val important: Boolean = false,
    val dueDay: DayKey? = null,
    val dueMinute: Int? = null,
    val doneAt: Instant? = null,
    val createdAt: Instant,
)

@Serializable
data class WaterEntry(val ml: Int, val at: Instant)

@Serializable
data class SessionRecord(val title: String, val category: Category, val minutes: Int, val at: Instant)

internal object StatusMap : UuidMapSerializer<BlockStatus>(BlockStatus.serializer())
internal object StepsMap : UuidMapSerializer<Set<Int>>(SetSerializer(Int.serializer()))
internal object DateMap : UuidMapSerializer<Instant>(DateSerializer)
internal object MinuteMap : UuidMapSerializer<Int>(Int.serializer())

@Serializable
data class DayLog(
    /** Plano congelado do dia: mudar a rotina depois não reescreve o histórico. */
    val plannedIDs: List<UUID> = emptyList(),
    val waterGoalMl: Int = 0,
    @Serializable(StatusMap::class) val status: Map<UUID, BlockStatus> = emptyMap(),
    @Serializable(StepsMap::class) val stepsDone: Map<UUID, Set<Int>> = emptyMap(),
    val water: List<WaterEntry> = emptyList(),
    val sessions: List<SessionRecord> = emptyList(),
    /** Lembretes adiados (bloco ou tarefa → novo horário). */
    @Serializable(DateMap::class) val snoozes: Map<UUID, Instant> = emptyMap(),
    /** Novo início só neste dia (bloco → minuto). A rotina da semana não muda. */
    @Serializable(MinuteMap::class) val moves: Map<UUID, Int> = emptyMap(),
    /** Folga: sem blocos nem avisos, e não conta nem quebra a sequência. */
    val off: Boolean = false,
) {
    val waterMl: Int get() = water.sumOf { it.ml }
}

@Serializable
data class Settings(
    val wakeMinute: Int = 6 * 60 + 30,
    val sleepMinute: Int = 22 * 60 + 30,
    val waterGoalMl: Int = 2000,
    val cupMl: Int = 250,
    val waterReminders: Boolean = true,
    val waterEveryMinutes: Int = 90,
    val blockReminders: Boolean = true,
    val followUps: Boolean = true,
    val dailySummaries: Boolean = true,
    /** No iPhone, a Ilha; no Android, a notificação fixa do dia. */
    val islandDay: Boolean = true,
    val calendarEnabled: Boolean = false,
    val leftHanded: Boolean = false,
    val restSeconds: Int = 60,
)

@Serializable
data class ActiveSession(
    val blockID: UUID? = null,
    val title: String,
    val category: Category,
    val startedAt: Instant,
    val plannedSeconds: Double,
    val pausedAt: Instant? = null,
    val pausedSeconds: Double = 0.0,
    val restEndsAt: Instant? = null,
) {
    /** Fim previsto se a sessão estiver correndo. */
    val endDate: Instant get() = startedAt.plusSec(plannedSeconds + pausedSeconds)
    val isPaused: Boolean get() = pausedAt != null

    /** Nunca passa do planejado: esquecer o timer ligado não infla o histórico. */
    fun elapsed(now: Instant): Double =
        minOf(plannedSeconds, maxOf(0.0, (pausedAt ?: now).since(startedAt) - pausedSeconds))
    fun remaining(now: Instant): Double = plannedSeconds - elapsed(now)
    fun isOver(now: Instant): Boolean = remaining(now) <= 0
}

@Serializable
data class AppData(
    // Exigidos no arquivo: evita aceitar um JSON qualquer como se fosse um backup vazio.
    @Required val onboarded: Boolean = false,
    @Required val blocks: List<RoutineBlock> = emptyList(),
    val settings: Settings = Settings(),
    val tasks: List<WorkTask> = emptyList(),
    val days: Map<DayKey, DayLog> = emptyMap(),
    val session: ActiveSession? = null,
)
