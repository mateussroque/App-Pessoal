package app.pessoal.rotina.core

import java.time.Instant

// Mesmas regras de Starter, em Core/Sources/RotinaCore/Engine.swift.

/** O que a conversa inicial oferece, já com um palpite de dias e horários. */
fun suggestions(wake: Int, sleep: Int): List<RoutineBlock> {
    val uteis = (2..6).toSet()
    val todos = (1..7).toSet()
    fun own(id: String, label: String, icon: String, color: String, timer: Boolean = true) = Category(id, label, icon, color, timer)
    fun b(title: String, c: Category, start: Int, minutes: Int, days: Set<Int> = todos, lead: Int = 5) =
        RoutineBlock(title = title, category = c, weekdays = days, startMinute = (start + 1440) % 1440, durationMinutes = minutes, reminderLead = lead)
    return listOf(
        b("Trabalho", Category.TRABALHO, 540, 540, uteis),
        b("Estudo", Category.ESTUDO, 1230, 50, uteis),
        b("Treino", Category.TREINO, 1080, 60, setOf(2, 4, 6), lead = 15),
        b("Café da manhã", Category.REFEICAO, wake + 30, 30, lead = 0),
        b("Almoço", Category.REFEICAO, 750, 45, lead = 0),
        b("Lanche", Category.REFEICAO, 960, 20, lead = 0),
        b("Jantar", Category.REFEICAO, 1170, 40, lead = 0),
        b("Preparar o amanhã", Category.PESSOAL, sleep - 45, 15),
        b("Deslocamento", own("deslocamento", "Deslocamento", "carro", "azul", timer = false), 510, 30, uteis),
        b("Casa", own("casa", "Casa", "casa", "marrom"), 600, 60, setOf(7)),
        b("Compras", own("compras", "Compras", "compras", "amarelo"), 660, 60, setOf(7)),
        b("Leitura", own("leitura", "Leitura", "leitura", "roxo"), sleep - 75, 30),
        b("Meditação", own("meditacao", "Meditação", "mente", "menta"), wake + 10, 10, lead = 0),
        b("Banho", own("banho", "Banho", "banho", "menta", timer = false), wake + 15, 15, lead = 0),
        b("Remédio", own("remedio", "Remédio", "remedio", "vermelho", timer = false), wake + 30, 5, lead = 0),
        b("Família", own("familia", "Família", "familia", "rosa", timer = false), 1140, 60),
        b("Pet", own("pet", "Pet", "pet", "marrom", timer = false), wake + 15, 20, lead = 0),
        b("Lazer", own("lazer", "Lazer", "jogo", "roxo", timer = false), 1290, 60),
    )
}

/** O que já vem marcado na conversa. */
val usualSuggestions = setOf("Trabalho", "Estudo", "Treino", "Café da manhã", "Almoço", "Jantar")

/** Um palpite para algo que só a pessoa conhece. */
fun customSuggestion(activity: Category): RoutineBlock =
    RoutineBlock(title = activity.label, category = activity, startMinute = 1140, durationMinutes = 30, reminderLead = 5)

fun question(b: RoutineBlock): String = when (b.title) {
    "Trabalho" -> "Quando você trabalha?"
    "Estudo" -> "Quando você estuda?"
    "Treino" -> "Quando você treina?"
    else -> "${b.title}: quando é?"
}

/** Um assunto da conversa. O mesmo nome em horários diferentes é um assunto só. */
data class StarterTopic(val title: String, val blocks: List<RoutineBlock>, val chosen: Boolean)

/** Na primeira vez, os palpites. Depois, a rotina que já existe vem marcada, e o resto fica como sugestão. */
fun AppData.starterTopics(): List<StarterTopic> {
    val mine = blocks.sortedBy { DayClock.order(it.startMinute) }.groupBy { it.title }.map { (title, list) -> StarterTopic(title, list, true) }
    val others = suggestions(settings.wakeMinute, settings.sleepMinute).filter { s -> mine.none { it.title == s.title } }.map { s ->
        StarterTopic(s.title, listOf(s.copy(category = activities.find { it.id == s.category.id } ?: s.category)), !onboarded && s.title in usualSuggestions)
    }
    return mine + others
}

/** Junta as respostas: guarda as atividades novas e começa a rotina. O que já existia mantém o histórico. */
fun AppData.startRoutine(blocks: List<RoutineBlock>, settings: Settings, now: Instant): AppData {
    val before = this.blocks.associateBy { it.id }
    // Horário novo vale já hoje, mesmo que o bloco estivesse adiado.
    val moved = blocks.filter { b -> before[b.id]?.let { it.startMinute != b.startMinute } == true }.map { it.id }.toSet()
    val started = copy(
        onboarded = true, settings = settings, blocks = blocks.map { if (it.id in before) it else it.copy(createdAt = now) },
        days = if (moved.isEmpty()) days else days.mapValues { (_, log) -> log.copy(moves = log.moves - moved) },
    )
    return blocks.fold(started) { d, b -> d.saveActivity(b.category) }
}
