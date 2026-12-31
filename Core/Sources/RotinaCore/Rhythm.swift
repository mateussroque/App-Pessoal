import Foundation

// Mesmas regras de kotlin/core (Ritmo.kt).

public let rhythmDays = 28

/// Como um bloco foi nas últimas semanas. `usual`: a hora em que a pessoa costuma começar, quando é bem diferente da marcada.
public struct Rhythm: Equatable, Identifiable, Sendable {
    public var block: RoutineBlock
    public var done: Int
    public var planned: Int
    public var usual: Int?
    public var id: UUID { block.id }
    public var rate: Double { Double(done) / Double(planned) }
}

public extension AppData {
    /// O que menos aconteceu vem primeiro. Hoje só conta o que já foi resolvido; folga não conta.
    func rhythm(_ now: Date, _ clock: DayClock) -> [Rhythm] {
        let today = clock.key(for: now)
        let window = (0..<rhythmDays).map { clock.adding(-$0, to: today) }.compactMap { key in days[key].flatMap { $0.off ? nil : (key: key, log: $0) } }
        return blocks.filter(\.isActive).compactMap { b -> Rhythm? in
            let planned = window.filter { $0.log.plannedIDs.contains(b.id) && ($0.key != today || $0.log.status[b.id] != nil) }
            guard planned.count >= 3 else { return nil }
            let done = planned.filter { ($0.log.status[b.id]?.points ?? 0) > 0 }.count
            return Rhythm(block: b, done: done, planned: planned.count, usual: usual(b, window.map(\.log), clock))
        }.sorted { ($0.rate, DayClock.order($0.block.startMinute), $0.id.uuidString) < ($1.rate, DayClock.order($1.block.startMinute), $1.id.uuidString) }
    }

    private func usual(_ b: RoutineBlock, _ logs: [DayLog], _ clock: DayClock) -> Int? {
        // Dois blocos com o mesmo nome: não dá para saber de qual foi o timer.
        guard blocks.filter({ $0.title == b.title }).count == 1 else { return nil }
        let starts = logs.flatMap(\.sessions).filter { $0.title == b.title }.map { DayClock.order(clock.minute(of: $0.at)) }.sorted()
        guard starts.count >= 3 else { return nil }
        let middle = (starts[starts.count / 2] + 2) / 5 * 5
        return abs(middle - DayClock.order(b.startMinute)) >= 30 ? middle % 1440 : nil
    }

    /// Minutos de foco de uma semana: 0 = a que termina hoje, 1 = a anterior.
    func focusMinutes(weeksAgo: Int, _ now: Date, _ clock: DayClock) -> Int {
        let today = clock.key(for: now)
        return (0..<7).reduce(0) { $0 + log(clock.adding(-(weeksAgo * 7 + $1), to: today)).sessions.reduce(0) { $0 + $1.minutes } }
    }
}
