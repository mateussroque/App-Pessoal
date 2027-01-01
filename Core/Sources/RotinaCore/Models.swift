import Foundation

/// O que a pessoa faz no dia: as cinco de fábrica e as que ela criar.
/// Cada bloco leva a sua junto, então nada quebra se ela for apagada da lista.
public struct Category: Codable, Hashable, Identifiable, Sendable {
    public var id: String
    public var label: String
    /// Nomes neutros: cada sistema tem o próprio desenho e a própria cor.
    public var icon: String
    public var color: String
    /// Sem timer, é só marcar (refeição, remédio).
    public var hasTimer: Bool

    public init(id: String = UUID().uuidString, label: String, icon: String = "estrela", color: String = "roxo", hasTimer: Bool = true) {
        self.id = id; self.label = label; self.icon = icon; self.color = color; self.hasTimer = hasTimer
    }

    public static let estudo = Category(id: "estudo", label: "Estudo", icon: "livro", color: "indigo")
    public static let treino = Category(id: "treino", label: "Treino", icon: "haltere", color: "laranja")
    public static let trabalho = Category(id: "trabalho", label: "Trabalho", icon: "maleta", color: "azul")
    public static let refeicao = Category(id: "refeicao", label: "Refeição", icon: "talher", color: "verde", hasTimer: false)
    public static let pessoal = Category(id: "pessoal", label: "Pessoal", icon: "coracao", color: "rosa")
    public static let builtIn = [estudo, treino, trabalho, refeicao, pessoal]

    public static let icons = ["estrela", "livro", "leitura", "escola", "maleta", "codigo", "haltere", "corrida", "bicicleta", "mente",
                               "talher", "cafe", "coracao", "familia", "pessoas", "ajuda", "pet", "planta", "casa", "cama",
                               "banho", "remedio", "compras", "dinheiro", "carro", "telefone", "musica", "jogo", "tela", "arte"]
    public static let colors = ["indigo", "roxo", "rosa", "vermelho", "laranja", "amarelo", "verde", "menta", "azul", "marrom"]

    /// Nome do ícone ou da cor para o leitor de tela.
    public static func spoken(_ key: String) -> String {
        ["indigo": "índigo", "codigo": "código", "cafe": "café", "coracao": "coração", "familia": "família", "remedio": "remédio", "musica": "música"][key] ?? key
    }

    public var isBuiltIn: Bool { Self.builtIn.contains { $0.id == id } }

    private enum Keys: String, CodingKey { case id, label, icon, color, hasTimer }

    /// As de fábrica são gravadas só pelo nome, como sempre foram: os arquivos antigos continuam abrindo.
    public init(from decoder: Decoder) throws {
        if let id = try? decoder.singleValueContainer().decode(String.self) {
            guard let known = Self.builtIn.first(where: { $0.id == id }) else {
                throw DecodingError.dataCorrupted(.init(codingPath: decoder.codingPath, debugDescription: "Atividade desconhecida: \(id)"))
            }
            self = known
            return
        }
        let c = try decoder.container(keyedBy: Keys.self)
        id = try c.decode(String.self, forKey: .id)
        label = try c.decode(String.self, forKey: .label)
        icon = try c.decodeIfPresent(String.self, forKey: .icon) ?? "estrela"
        color = try c.decodeIfPresent(String.self, forKey: .color) ?? "roxo"
        hasTimer = try c.decodeIfPresent(Bool.self, forKey: .hasTimer) ?? true
    }

    public func encode(to encoder: Encoder) throws {
        if isBuiltIn {
            var c = encoder.singleValueContainer()
            try c.encode(id)
            return
        }
        var c = encoder.container(keyedBy: Keys.self)
        try c.encode(id, forKey: .id)
        try c.encode(label, forKey: .label)
        try c.encode(icon, forKey: .icon)
        try c.encode(color, forKey: .color)
        try c.encode(hasTimer, forKey: .hasTimer)
    }
}

public enum BlockStatus: String, Codable, Sendable {
    case done, offPlan, skipped

    public var points: Double {
        switch self {
        case .done: 1
        case .offPlan: 0.5
        case .skipped: 0
        }
    }
}

public struct RoutineBlock: Codable, Identifiable, Equatable, Sendable {
    public var id: UUID
    public var title: String
    public var category: Category
    /// 1 = domingo … 7 = sábado (padrão do Calendar).
    public var weekdays: Set<Int>
    public var startMinute: Int
    public var durationMinutes: Int
    /// Minutos de antecedência do lembrete; nil = sem lembrete.
    public var reminderLead: Int?
    public var steps: [String]
    public var isActive: Bool
    /// Um bloco criado depois do próprio horário só começa a valer na próxima ocorrência.
    public var createdAt: Date?

    public init(id: UUID = UUID(), title: String, category: Category, weekdays: Set<Int> = Set(1...7),
                startMinute: Int, durationMinutes: Int, reminderLead: Int? = 5,
                steps: [String] = [], isActive: Bool = true, createdAt: Date? = nil) {
        self.id = id; self.title = title; self.category = category; self.weekdays = weekdays
        self.startMinute = startMinute; self.durationMinutes = durationMinutes
        self.reminderLead = reminderLead; self.steps = steps; self.isActive = isActive; self.createdAt = createdAt
    }

    /// Um período inteiro (o expediente), não uma tarefa de uma sentada.
    public var isLong: Bool { durationMinutes > 120 }
    /// Quanto dura o timer: num período longo, uma rodada de foco de cada vez.
    public var focusMinutes: Int { isLong ? 50 : durationMinutes }
    public var endMinute: Int {
        get { (startMinute + durationMinutes) % 1440 }
        set { durationMinutes = max(5, (newValue - startMinute + 1440) % 1440) }
    }
}

public struct WorkTask: Codable, Identifiable, Equatable, Sendable {
    public var id: UUID
    public var title: String
    public var important: Bool
    public var dueDay: DayKey?
    public var dueMinute: Int?
    public var repeats: TaskRepeat?
    public var doneAt: Date?
    public var createdAt: Date
    /// Anotações livres: endereço, telefone, o que não esquecer.
    public var note: String?
    /// As partes, cada uma com o seu círculo. nil = nenhuma.
    public var items: [TaskItem]?

    public init(id: UUID = UUID(), title: String, important: Bool = false, dueDay: DayKey? = nil,
                dueMinute: Int? = nil, repeats: TaskRepeat? = nil, doneAt: Date? = nil, createdAt: Date) {
        self.id = id; self.title = title; self.important = important; self.dueDay = dueDay
        self.dueMinute = dueMinute; self.repeats = repeats; self.doneAt = doneAt; self.createdAt = createdAt
    }
}

public struct WaterEntry: Codable, Equatable, Sendable {
    public var ml: Int
    public var at: Date
}

public struct SessionRecord: Codable, Equatable, Sendable {
    public var title: String
    public var category: Category
    public var minutes: Int
    public var at: Date

    public init(title: String, category: Category, minutes: Int, at: Date) {
        self.title = title; self.category = category; self.minutes = minutes; self.at = at
    }
}

public struct DayLog: Codable, Equatable, Sendable {
    /// Plano congelado do dia: mudar a rotina depois não reescreve o histórico.
    public var plannedIDs: [UUID] = []
    public var waterGoalMl = 0
    public var status: [UUID: BlockStatus] = [:]
    public var stepsDone: [UUID: Set<Int>] = [:]
    public var water: [WaterEntry] = []
    public var sessions: [SessionRecord] = []
    /// Lembretes adiados (bloco ou tarefa → novo horário).
    public var snoozes: [UUID: Date] = [:]
    /// Novo início só neste dia (bloco → minuto). A rotina da semana não muda.
    public var moves: [UUID: Int] = [:]
    /// Folga: sem blocos nem avisos, e não conta nem quebra a sequência.
    public var off = false
    /// Carga usada em cada exercício, em gramas.
    public var loads: [String: Int] = [:]
    /// O que a pessoa escreveu sobre o dia. Vazio = nada.
    public var note = ""
    /// Blocos que não acontecem neste dia, como o trabalho no feriado. Não contam nem avisam.
    public var removed: Set<UUID> = []

    public var waterMl: Int { water.reduce(0) { $0 + $1.ml } }
    public init() {}

    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        plannedIDs = try c.decodeIfPresent([UUID].self, forKey: .plannedIDs) ?? []
        waterGoalMl = try c.decodeIfPresent(Int.self, forKey: .waterGoalMl) ?? 0
        status = try c.decodeIfPresent([UUID: BlockStatus].self, forKey: .status) ?? [:]
        stepsDone = try c.decodeIfPresent([UUID: Set<Int>].self, forKey: .stepsDone) ?? [:]
        water = try c.decodeIfPresent([WaterEntry].self, forKey: .water) ?? []
        sessions = try c.decodeIfPresent([SessionRecord].self, forKey: .sessions) ?? []
        snoozes = try c.decodeIfPresent([UUID: Date].self, forKey: .snoozes) ?? [:]
        moves = try c.decodeIfPresent([UUID: Int].self, forKey: .moves) ?? [:]
        off = try c.decodeIfPresent(Bool.self, forKey: .off) ?? false
        loads = try c.decodeIfPresent([String: Int].self, forKey: .loads) ?? [:]
        note = try c.decodeIfPresent(String.self, forKey: .note) ?? ""
        removed = try c.decodeIfPresent(Set<UUID>.self, forKey: .removed) ?? []
    }
}

public struct Settings: Codable, Equatable, Sendable {
    public var wakeMinute = 6 * 60 + 30
    public var sleepMinute = 22 * 60 + 30
    public var waterGoalMl = 2000
    public var cupMl = 250
    public var waterReminders = true
    public var waterEveryMinutes = 90
    public var blockReminders = true
    public var followUps = true
    public var dailySummaries = true
    public var islandDay = true
    public var calendarEnabled = false
    public var leftHanded = false
    public var restSeconds = 60
    public init() {}

    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        let d = Settings()
        wakeMinute = try c.decodeIfPresent(Int.self, forKey: .wakeMinute) ?? d.wakeMinute
        sleepMinute = try c.decodeIfPresent(Int.self, forKey: .sleepMinute) ?? d.sleepMinute
        waterGoalMl = try c.decodeIfPresent(Int.self, forKey: .waterGoalMl) ?? d.waterGoalMl
        cupMl = try c.decodeIfPresent(Int.self, forKey: .cupMl) ?? d.cupMl
        waterReminders = try c.decodeIfPresent(Bool.self, forKey: .waterReminders) ?? d.waterReminders
        waterEveryMinutes = try c.decodeIfPresent(Int.self, forKey: .waterEveryMinutes) ?? d.waterEveryMinutes
        blockReminders = try c.decodeIfPresent(Bool.self, forKey: .blockReminders) ?? d.blockReminders
        followUps = try c.decodeIfPresent(Bool.self, forKey: .followUps) ?? d.followUps
        dailySummaries = try c.decodeIfPresent(Bool.self, forKey: .dailySummaries) ?? d.dailySummaries
        islandDay = try c.decodeIfPresent(Bool.self, forKey: .islandDay) ?? d.islandDay
        calendarEnabled = try c.decodeIfPresent(Bool.self, forKey: .calendarEnabled) ?? d.calendarEnabled
        leftHanded = try c.decodeIfPresent(Bool.self, forKey: .leftHanded) ?? d.leftHanded
        restSeconds = try c.decodeIfPresent(Int.self, forKey: .restSeconds) ?? d.restSeconds
    }
}

public struct ActiveSession: Codable, Equatable, Sendable {
    public var blockID: UUID?
    public var title: String
    public var category: Category
    public var startedAt: Date
    public var plannedSeconds: Double
    public var pausedAt: Date?
    public var pausedSeconds: Double = 0
    public var restEndsAt: Date?
    /// Quanto o timer marcava quando o passo da vez começou.
    public var stepFrom: Double?
    /// A tarefa em que a pessoa está trabalhando. O fim do tempo não a conclui: pode faltar mais uma rodada.
    public var taskID: UUID?
    /// Duração de uma rodada, quando há pausa entre elas.
    public var round: Double?

    /// Fim previsto se a sessão estiver correndo.
    public var endDate: Date { startedAt.addingTimeInterval(plannedSeconds + pausedSeconds) }
    public var isPaused: Bool { pausedAt != nil }
    /// Fim da pausa entre rodadas.
    public var breakEndsAt: Date? { isPaused ? restEndsAt : nil }

    /// Nunca passa do planejado: esquecer o timer ligado não infla o histórico.
    public func elapsed(_ now: Date) -> Double {
        min(plannedSeconds, max(0, (pausedAt ?? now).timeIntervalSince(startedAt) - pausedSeconds))
    }
    public func remaining(_ now: Date) -> Double { plannedSeconds - elapsed(now) }
    public func isOver(_ now: Date) -> Bool { remaining(now) <= 0 }
    /// O tempo acabou, ou a pessoa está na pausa depois de uma rodada inteira.
    public func isComplete(_ now: Date) -> Bool { isOver(now) || breakEndsAt != nil }
}

/// Quem ainda pode interromper enquanto uma atividade silencia o aparelho.
/// No Android vale o que está aqui; no iPhone e no Windows, quem escolhe são os ajustes do sistema.
public struct QuietRule: Codable, Hashable, Sendable {
    public enum People: String, Codable, Sendable { case none, starred, contacts, anyone }
    public var calls: People
    public var messages: People
    /// Quem liga duas vezes seguidas passa: costuma ser urgente.
    public var repeatCallers: Bool

    public init(calls: People = .starred, messages: People = .none, repeatCallers: Bool = true) {
        self.calls = calls; self.messages = messages; self.repeatCallers = repeatCallers
    }
}

public struct AppData: Codable, Equatable, Sendable {
    public var onboarded = false
    public var settings = Settings()
    public var blocks: [RoutineBlock] = []
    public var tasks: [WorkTask] = []
    public var days: [DayKey: DayLog] = [:]
    public var session: ActiveSession?
    /// Atividades criadas pela pessoa.
    public var activities: [Category] = []
    /// Atividades que silenciam o aparelho enquanto o timer corre (id da atividade → regra).
    public var quiet: [String: QuietRule] = [:]
    /// Minutos de foco que a pessoa quer por semana em cada atividade (id da atividade → minutos).
    public var goals: [String: Int] = [:]
    public init() {}

    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        // Exigidos: evita aceitar um JSON qualquer como se fosse um backup vazio.
        onboarded = try c.decode(Bool.self, forKey: .onboarded)
        blocks = try c.decode([RoutineBlock].self, forKey: .blocks)
        settings = try c.decodeIfPresent(Settings.self, forKey: .settings) ?? Settings()
        tasks = try c.decodeIfPresent([WorkTask].self, forKey: .tasks) ?? []
        days = try c.decodeIfPresent([DayKey: DayLog].self, forKey: .days) ?? [:]
        session = try c.decodeIfPresent(ActiveSession.self, forKey: .session)
        activities = try c.decodeIfPresent([Category].self, forKey: .activities) ?? []
        quiet = try c.decodeIfPresent([String: QuietRule].self, forKey: .quiet) ?? [:]
        goals = try c.decodeIfPresent([String: Int].self, forKey: .goals) ?? [:]
    }
}
