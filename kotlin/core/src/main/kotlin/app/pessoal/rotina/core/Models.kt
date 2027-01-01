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

/**
 * O que a pessoa faz no dia: as cinco de fábrica e as que ela criar.
 * Cada bloco leva a sua junto, então nada quebra se ela for apagada da lista.
 */
@Serializable(CategorySerializer::class)
data class Category(
    val id: String = UUID.randomUUID().toString().uppercase(),
    val label: String,
    /** Nomes neutros: cada sistema tem o próprio desenho e a própria cor. */
    val icon: String = "estrela",
    val color: String = "roxo",
    /** Sem timer, é só marcar (refeição, remédio). */
    val hasTimer: Boolean = true,
) {
    val isBuiltIn: Boolean get() = builtIn.any { it.id == id }

    companion object {
        val ESTUDO = Category("estudo", "Estudo", "livro", "indigo")
        val TREINO = Category("treino", "Treino", "haltere", "laranja")
        val TRABALHO = Category("trabalho", "Trabalho", "maleta", "azul")
        val REFEICAO = Category("refeicao", "Refeição", "talher", "verde", hasTimer = false)
        val PESSOAL = Category("pessoal", "Pessoal", "coracao", "rosa")
        val builtIn = listOf(ESTUDO, TREINO, TRABALHO, REFEICAO, PESSOAL)

        val icons = listOf(
            "estrela", "livro", "leitura", "escola", "maleta", "codigo", "haltere", "corrida", "bicicleta", "mente",
            "talher", "cafe", "coracao", "familia", "pessoas", "ajuda", "pet", "planta", "casa", "cama",
            "banho", "remedio", "compras", "dinheiro", "carro", "telefone", "musica", "jogo", "tela", "arte",
        )
        val colors = listOf("indigo", "roxo", "rosa", "vermelho", "laranja", "amarelo", "verde", "menta", "azul", "marrom")

        /** Nome do ícone ou da cor para o leitor de tela. */
        fun spoken(key: String): String = mapOf(
            "indigo" to "índigo", "codigo" to "código", "cafe" to "café", "coracao" to "coração",
            "familia" to "família", "remedio" to "remédio", "musica" to "música",
        )[key] ?: key
    }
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
) {
    /** Um período inteiro (o expediente), não uma tarefa de uma sentada. */
    val isLong: Boolean get() = durationMinutes > 120
    /** Quanto dura o timer: num período longo, uma rodada de foco de cada vez. */
    val focusMinutes: Int get() = if (isLong) 50 else durationMinutes
    val endMinute: Int get() = (startMinute + durationMinutes) % 1440
    fun endingAt(minute: Int) = copy(durationMinutes = maxOf(5, (minute - startMinute + 1440) % 1440))
}

@Serializable
data class WorkTask(
    val id: UUID = UUID.randomUUID(),
    val title: String,
    val important: Boolean = false,
    val dueDay: DayKey? = null,
    val dueMinute: Int? = null,
    val repeats: TaskRepeat? = null,
    val doneAt: Instant? = null,
    val createdAt: Instant,
    /** Anotações livres: endereço, telefone, o que não esquecer. */
    val note: String? = null,
    /** As partes, cada uma com o seu círculo. null = nenhuma. */
    val items: List<TaskItem>? = null,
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
    /** Carga usada em cada exercício, em gramas. */
    val loads: Map<String, Int> = emptyMap(),
    /** O que a pessoa escreveu sobre o dia. Vazio = nada. */
    val note: String = "",
    /** Blocos que não acontecem neste dia, como o trabalho no feriado. Não contam nem avisam. */
    val removed: Set<UUID> = emptySet(),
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
    /** Quanto o timer marcava quando o passo da vez começou. */
    val stepFrom: Double? = null,
    /** A tarefa em que a pessoa está trabalhando. O fim do tempo não a conclui: pode faltar mais uma rodada. */
    val taskID: UUID? = null,
    /** Duração de uma rodada, quando há pausa entre elas. */
    val round: Double? = null,
) {
    /** Fim previsto se a sessão estiver correndo. */
    val endDate: Instant get() = startedAt.plusSec(plannedSeconds + pausedSeconds)
    val isPaused: Boolean get() = pausedAt != null
    /** Fim da pausa entre rodadas. */
    val breakEndsAt: Instant? get() = restEndsAt.takeIf { isPaused }

    /** Nunca passa do planejado: esquecer o timer ligado não infla o histórico. */
    fun elapsed(now: Instant): Double =
        minOf(plannedSeconds, maxOf(0.0, (pausedAt ?: now).since(startedAt) - pausedSeconds))
    fun remaining(now: Instant): Double = plannedSeconds - elapsed(now)
    fun isOver(now: Instant): Boolean = remaining(now) <= 0
    /** O tempo acabou, ou a pessoa está na pausa depois de uma rodada inteira. */
    fun isComplete(now: Instant): Boolean = isOver(now) || breakEndsAt != null
}

/**
 * Quem ainda pode interromper enquanto uma atividade silencia o aparelho.
 * No Android vale o que está aqui; no iPhone e no Windows, quem escolhe são os ajustes do sistema.
 */
@Serializable
data class QuietRule(
    val calls: People = People.STARRED,
    val messages: People = People.NONE,
    /** Quem liga duas vezes seguidas passa: costuma ser urgente. */
    val repeatCallers: Boolean = true,
) {
    @Serializable
    enum class People { @SerialName("none") NONE, @SerialName("starred") STARRED, @SerialName("contacts") CONTACTS, @SerialName("anyone") ANYONE }
}

/** Um período silenciado: por qual atividade, com que regra e até quando. */
data class QuietSpan(val activity: Category, val rule: QuietRule, val until: Instant)

@Serializable
data class AppData(
    // Exigidos no arquivo: evita aceitar um JSON qualquer como se fosse um backup vazio.
    @Required val onboarded: Boolean = false,
    @Required val blocks: List<RoutineBlock> = emptyList(),
    val settings: Settings = Settings(),
    val tasks: List<WorkTask> = emptyList(),
    val days: Map<DayKey, DayLog> = emptyMap(),
    val session: ActiveSession? = null,
    /** Atividades criadas pela pessoa. */
    val activities: List<Category> = emptyList(),
    /** Atividades que silenciam o aparelho enquanto o timer corre (id da atividade → regra). */
    val quiet: Map<String, QuietRule> = emptyMap(),
    /** Minutos de foco que a pessoa quer por semana em cada atividade (id da atividade → minutos). */
    val goals: Map<String, Int> = emptyMap(),
)
