import Foundation

/// "50 min", "1 h", "2 h 30 min"
public func durationText(_ m: Int) -> String {
    if m < 60 { return "\(m) min" }
    return m % 60 == 0 ? "\(m / 60) h" : "\(m / 60) h \(m % 60) min"
}

/// "3 h de 10 h"; sem objetivo, só "3 h".
public func goalText(_ minutes: Int, _ goal: Int) -> String { goal > 0 ? "\(durationText(minutes)) de \(durationText(goal))" : durationText(minutes) }

/// Objetivos por semana oferecidos, em minutos.
public let goalOptions = [1, 2, 3, 4, 5, 7, 10, 15, 20, 30, 40].map { $0 * 60 }

/// O dia em ordem, com os espaços livres e o que acontece dentro de outra coisa.
public enum DaySlot: Equatable, Sendable {
    /// `during`: o que já estava acontecendo quando este começa ("Trabalho", no caso do almoço).
    case block(RoutineBlock, during: String?)
    case free(start: Int, minutes: Int)

    public static func plan(_ blocks: [RoutineBlock], wake: Int, sleep: Int) -> [DaySlot] {
        var out: [DaySlot] = []
        var open: [(title: String, end: Int)] = []
        var cursor = DayClock.order(wake)
        var bed = DayClock.order(sleep)
        if bed <= cursor { bed += 1440 }
        func gap(until end: Int) {
            if end - cursor >= 30 { out.append(.free(start: cursor % 1440, minutes: end - cursor)) }
        }
        for b in blocks.sorted(by: { (DayClock.order($0.startMinute), -$0.durationMinutes, $0.title) < (DayClock.order($1.startMinute), -$1.durationMinutes, $1.title) }) {
            guard b.isActive else { out.append(.block(b, during: nil)); continue }
            let start = DayClock.order(b.startMinute), end = start + b.durationMinutes
            gap(until: start)
            open.removeAll { $0.end <= start }
            out.append(.block(b, during: open.last?.title))
            open.append((b.title, end))
            cursor = max(cursor, end)
        }
        gap(until: bed)
        return out
    }
}
