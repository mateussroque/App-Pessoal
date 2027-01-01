import Foundation

// Mesmas regras de kotlin/core (Repete.kt).

/// De quando em quando a tarefa volta: em dias da semana (`days`) ou a cada tantos meses (`months`: 1 = mês, 12 = ano).
public struct TaskRepeat: Codable, Hashable, Sendable {
    public var days: Set<Int>
    public var months: Int
    /// O dia que vale nos meses que o têm: quem paga dia 31 paga dia 28 em fevereiro e volta ao 31.
    public var monthDay: Int?

    public init(days: Set<Int> = [], months: Int = 0, monthDay: Int? = nil) {
        self.days = days; self.months = months; self.monthDay = monthDay
    }

    public static let daily = TaskRepeat(days: Set(1...7))
    public static let workdays = TaskRepeat(days: Set(2...6))
    public static let monthly = TaskRepeat(months: 1)
    public static let yearly = TaskRepeat(months: 12)

    public var text: String {
        if days.isEmpty { return months == 12 ? "Todo ano" : "Todo mês" }
        if days == Self.workdays.days { return "Dias úteis" }
        guard days.count == 1, let day = days.first, (1...7).contains(day) else { return weekdaysText(days) }
        return ["Todo domingo", "Toda segunda", "Toda terça", "Toda quarta", "Toda quinta", "Toda sexta", "Todo sábado"][day - 1]
    }
}

public extension UUID {
    /// Sempre o mesmo para a mesma tarefa: dois aparelhos que a concluem criam uma próxima só.
    var following: UUID {
        var bytes = withUnsafeBytes(of: uuid) { Array($0) }
        for i in stride(from: 15, through: 8, by: -1) {
            bytes[i] &+= 1
            if bytes[i] != 0 { break }
        }
        return bytes.withUnsafeBytes { UUID(uuid: $0.loadUnaligned(as: uuid_t.self)) }
    }
}

public extension WorkTask {
    /// As escolhas do editor. O que foi dito de outro jeito ("terça e quinta") entra também.
    func repeatOptions(_ clock: DayClock) -> [TaskRepeat] {
        var out: [TaskRepeat] = [.daily, .workdays] + (dueDay.map { [TaskRepeat(days: [clock.weekday($0)])] } ?? []) + [.monthly, .yearly]
        guard let now = repeats else { return out }
        if let i = out.firstIndex(where: { $0.text == now.text }) { out[i] = now } else { out.append(now) }
        return out
    }

    /// A próxima vez, sempre depois de hoje: quem se atrasou não recebe uma pilha de tarefas iguais.
    func next(_ today: DayKey, _ clock: DayClock, _ now: Date) -> WorkTask? {
        guard let due = dueDay, let r = repeats else { return nil }
        let from = max(due, today)
        func on(_ day: DayKey, _ r: TaskRepeat) -> WorkTask {
            var t = self
            t.id = id.following; t.dueDay = day; t.doneAt = nil; t.createdAt = now; t.repeats = r
            t.items = items?.map { TaskItem(id: $0.id, text: $0.text) }
            return t
        }
        if !r.days.isEmpty { return (1...7).map { clock.adding($0, to: from) }.first { r.days.contains(clock.weekday($0)) }.map { on($0, r) } }
        let parts = due.split(separator: "-").compactMap { Int($0) }
        guard r.months > 0, parts.count == 3 else { return nil }
        func length(_ year: Int, _ month: Int) -> Int {
            let first = clock.midnight(String(format: "%04d-%02d-01", year, month))
            return clock.calendar.range(of: .day, in: .month, for: first)?.count ?? 28
        }
        let day = parts[2]
        let wanted = day == length(parts[0], parts[1]) ? max(r.monthDay ?? 0, day) : day
        var month = parts[0] * 12 + parts[1] - 1
        while true {
            month += r.months
            let key = String(format: "%04d-%02d-%02d", month / 12, month % 12 + 1, min(wanted, length(month / 12, month % 12 + 1)))
            if key > from { return on(key, TaskRepeat(months: r.months, monthDay: wanted)) }
        }
    }

    /// Muda a data. Quem repete em um dia da semana passa a repetir no dia novo.
    mutating func setDay(_ day: DayKey?, _ clock: DayClock) {
        dueDay = day
        if let day {
            if repeats?.days.count == 1 { repeats = TaskRepeat(days: [clock.weekday(day)]) }
        } else {
            dueMinute = nil
            repeats = nil
        }
    }
}

public extension AppData {
    private static var keptDays: Double { 60 }

    /// Concluir uma tarefa que repete cria a próxima; desfazer a tira, se ainda estiver aberta.
    mutating func setTask(_ id: UUID, done: Bool, _ now: Date, _ clock: DayClock) {
        guard let i = tasks.firstIndex(where: { $0.id == id }) else { return }
        let task = tasks[i]
        tasks[i].doneAt = done ? now : nil
        guard task.repeats != nil else { return }
        if !done {
            tasks.removeAll { $0.id == id.following && $0.doneAt == nil }
        } else if task.doneAt == nil {
            let old = now.addingTimeInterval(-Self.keptDays * 86_400)
            tasks.removeAll { $0.repeats != nil && ($0.doneAt ?? now) < old }
            if let next = task.next(clock.key(for: now), clock, now), !tasks.contains(where: { $0.id == next.id }) { tasks.append(next) }
        }
    }
}
