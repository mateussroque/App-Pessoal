import Foundation

/// Recorte mínimo que o app entrega aos widgets. Eles só leem; quem grava é o app.
public struct WidgetSnapshot: Codable, Equatable, Sendable {
    public struct Item: Codable, Equatable, Sendable {
        public var id: UUID
        public var title: String
        public var category: Category
        public var start: Date
        public var end: Date
    }
    public struct Task: Codable, Equatable, Sendable, Identifiable {
        public var id: UUID
        public var title: String
        public var important: Bool
        public var due: DayKey
        public var minute: Int?
    }
    public struct Day: Codable, Equatable, Sendable, Identifiable {
        public var id: DayKey
        public var score: Double?
        public var off: Bool
        public var isGood: Bool { (score ?? 0) >= AppData.goodDay }
    }
    public struct Goal: Codable, Equatable, Sendable, Identifiable {
        public var category: Category
        public var minutes: Int
        public var goal: Int
        public var id: String { category.id }
    }
    public var day: DayKey
    /// Os últimos 7 dias e os objetivos de foco da semana.
    public var week: [Day]?
    public var goals: [Goal]?
    /// Em aberto até amanhã. Opcional: o recorte gravado por uma versão anterior não tem.
    public var tasks: [Task]?
    public var items: [Item]
    public var waterMl: Int
    public var waterGoalMl: Int
    public var cupMl: Int

    public init(_ data: AppData, _ clock: DayClock, now: Date) {
        day = clock.key(for: now)
        waterMl = data.log(day).waterMl
        waterGoalMl = data.settings.waterGoalMl
        cupMl = data.settings.cupMl
        items = []
        let today = day
        week = (0..<7).reversed().map { clock.adding(-$0, to: today) }.map { Day(id: $0, score: data.score($0), off: data.log($0).off) }
        goals = data.allActivities.compactMap { c in data.goals[c.id].map { Goal(category: c, minutes: data.weekMinutes(c, now, clock), goal: $0) } }
        tasks = data.tasksForToday(clock.adding(1, to: today)).map {
            Task(id: $0.id, title: $0.title, important: $0.important, due: $0.dueDay ?? today, minute: $0.dueMinute)
        }
        for key in [day, clock.adding(1, to: day)] {
            items += data.blocks(on: key, clock).filter { data.status($0.id, on: key) == nil }.map {
                let start = clock.date(key, minute: $0.startMinute)
                return Item(id: $0.id, title: $0.title, category: $0.category, start: start,
                            end: start.addingTimeInterval(Double($0.durationMinutes) * 60))
            }
        }
    }

    /// Itens ainda não encerrados neste instante.
    public func upcoming(_ date: Date) -> [Item] { items.filter { $0.end > date } }
    /// Blocos do dia que terminaram sem marcação.
    public func missed(_ date: Date, _ clock: DayClock) -> Int {
        items.filter { $0.end <= date && clock.key(for: $0.start) == clock.key(for: date) }.count
    }
    /// Tarefas de hoje e atrasadas, na mesma ordem do app.
    public func openTasks(_ date: Date, _ clock: DayClock) -> [Task] { (tasks ?? []).filter { $0.due <= clock.key(for: date) } }
    /// Na segunda-feira os objetivos recomeçam, mesmo sem abrir o app.
    public func weekGoals(_ date: Date, _ clock: DayClock) -> [Goal] {
        let key = clock.key(for: date)
        guard key != day, clock.weekday(key) == 2 else { return goals ?? [] }
        return (goals ?? []).map { Goal(category: $0.category, minutes: 0, goal: $0.goal) }
    }
    /// O recorte cobre hoje e amanhã. Depois disso não há o que afirmar sem abrir o app.
    public func isExpired(_ date: Date, _ clock: DayClock) -> Bool { clock.key(for: date) > clock.adding(1, to: day) }
    /// A água zera sozinha na virada do dia, mesmo sem abrir o app.
    public func water(_ date: Date, _ clock: DayClock) -> Int { clock.key(for: date) == day ? waterMl : 0 }
}
