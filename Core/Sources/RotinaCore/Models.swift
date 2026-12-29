import Foundation

public enum Category: String, Codable, CaseIterable, Hashable, Sendable {
    case estudo, treino, trabalho, refeicao, pessoal

    public var label: String {
        switch self {
        case .estudo: "Estudo"
        case .treino: "Treino"
        case .trabalho: "Trabalho"
        case .refeicao: "Refeição"
        case .pessoal: "Pessoal"
        }
    }

    /// Refeições são só check; o resto pode virar sessão com timer.
    public var hasTimer: Bool { self != .refeicao }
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
}

public struct WorkTask: Codable, Identifiable, Equatable, Sendable {
    public var id: UUID
    public var title: String
    public var important: Bool
    public var dueDay: DayKey?
    public var dueMinute: Int?
    public var doneAt: Date?
    public var createdAt: Date

    public init(id: UUID = UUID(), title: String, important: Bool = false, dueDay: DayKey? = nil,
                dueMinute: Int? = nil, doneAt: Date? = nil, createdAt: Date) {
        self.id = id; self.title = title; self.important = important; self.dueDay = dueDay
        self.dueMinute = dueMinute; self.doneAt = doneAt; self.createdAt = createdAt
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

    /// Fim previsto se a sessão estiver correndo.
    public var endDate: Date { startedAt.addingTimeInterval(plannedSeconds + pausedSeconds) }
    public var isPaused: Bool { pausedAt != nil }

    /// Nunca passa do planejado: esquecer o timer ligado não infla o histórico.
    public func elapsed(_ now: Date) -> Double {
        min(plannedSeconds, max(0, (pausedAt ?? now).timeIntervalSince(startedAt) - pausedSeconds))
    }
    public func remaining(_ now: Date) -> Double { plannedSeconds - elapsed(now) }
    public func isOver(_ now: Date) -> Bool { remaining(now) <= 0 }
}

public struct AppData: Codable, Equatable, Sendable {
    public var onboarded = false
    public var settings = Settings()
    public var blocks: [RoutineBlock] = []
    public var tasks: [WorkTask] = []
    public var days: [DayKey: DayLog] = [:]
    public var session: ActiveSession?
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
    }
}
