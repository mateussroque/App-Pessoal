import Foundation

// Mesmas regras de kotlin/core (Ajuste.kt).

/// Um bloco e o novo início dele, só naquele dia.
public struct Shift: Equatable, Sendable {
    public var block: RoutineBlock
    public var minute: Int
}

private extension RoutineBlock {
    var from: Int { DayClock.order(startMinute) }
    var until: Int { from + durationMinutes }
}
private let last = 1440 + DayClock.cutoffMinute - 5 // não passa da virada do dia
private func up(_ m: Int) -> Int { (m + 4) / 5 * 5 }

extension AppData {
    /// Para quando vai um bloco adiado. O que já passou da hora conta a partir de agora.
    public func postponed(_ id: UUID, by minutes: Int, on key: DayKey, _ now: Date, _ clock: DayClock) -> Int? {
        guard let b = blocks(on: key, clock).first(where: { $0.id == id }) else { return nil }
        let nowOrder = key == clock.key(for: now) ? DayClock.order(clock.minute(of: now)) : 0
        return min(last, up(max(b.from, nowOrder) + minutes)) % 1440
    }

    /// O que precisa andar junto se `id` mudar para `minute`. Cada um anda só o necessário: um intervalo livre absorve o atraso.
    /// O que já acontecia ao mesmo tempo continua ao mesmo tempo. O expediente fica no lugar.
    public func pushed(by id: UUID, to minute: Int, on key: DayKey, _ clock: DayClock) -> [Shift] {
        let day = blocks(on: key, clock)
        guard let first = day.first(where: { $0.id == id }) else { return [] }
        let delay = DayClock.order(minute) - first.from
        guard delay > 0 else { return [] }
        var moved = [(until: first.until, delay: delay)]
        return day.filter { $0.id != id && !$0.isLong && $0.from >= first.from && status($0.id, on: key) == nil && session?.blockID != $0.id }
            .sorted { $0.from < $1.from }.compactMap { b in
                let need = moved.map { b.from < $0.until ? $0.delay : $0.until + $0.delay - b.from }.max()!
                guard need > 0 else { return nil }
                moved.append((b.until, need))
                return Shift(block: b, minute: min(last, up(b.from + need)) % 1440)
            }
    }

    /// O primeiro horário livre de `minutes` minutos entre `after` (perto da virada do dia, pode passar de 1440) e a hora de dormir. `busy` são os compromissos do calendário.
    public func freeMinute(_ minutes: Int, after: Int, on key: DayKey, _ clock: DayClock, busy: [ClosedRange<Int>] = [], ignoring: Set<UUID> = []) -> Int? {
        var taken = busy.map { (DayClock.order($0.lowerBound), DayClock.order($0.lowerBound) + $0.count - 1) }
        taken += blocks(on: key, clock).filter { !ignoring.contains($0.id) && status($0.id, on: key) == nil }.map { ($0.from, $0.until) }
        taken += tasks.filter { $0.doneAt == nil && $0.dueDay == key }.compactMap(\.dueMinute).map { (DayClock.order($0), DayClock.order($0) + 30) }
        var start = up(max(DayClock.order(after), DayClock.order(settings.wakeMinute)))
        while start + minutes <= DayClock.order(settings.sleepMinute) {
            guard let end = taken.filter({ start < $0.1 && $0.0 < start + minutes }).map(\.1).max() else { return start % 1440 }
            start = up(end)
        }
        return nil
    }

    /// O que ficou em aberto e ainda cabe no resto do dia. Refeição não entra: café da manhã às três da tarde não é café da manhã.
    /// O que acontecia dentro do expediente pode continuar dentro dele.
    public func fitMissed(_ now: Date, _ clock: DayClock, busy: [ClosedRange<Int>] = []) -> [Shift] {
        let key = clock.key(for: now), nowOrder = DayClock.order(clock.minute(of: now)), day = blocks(on: key, clock)
        let missed = day.filter { $0.until <= nowOrder && !$0.isLong && $0.category != .refeicao && status($0.id, on: key) == nil && session?.blockID != $0.id }
        let gone = Set(day.filter { $0.until <= nowOrder }.map(\.id))
        var plan = self
        return missed.compactMap { b in
            let around = day.filter { $0.isLong && b.from >= $0.from && b.from < $0.until }.map(\.id)
            // Cinco minutos de folga para a pessoa se preparar.
            guard let m = plan.freeMinute(b.durationMinutes, after: nowOrder + 5, on: key, clock, busy: busy,
                                          ignoring: gone.subtracting(plan.log(key).moves.keys).union(around)) else { return nil }
            plan.move(b.id, to: m, on: key)
            return Shift(block: b, minute: m)
        }
    }

    public mutating func move(_ shifts: [Shift], on key: DayKey) { for s in shifts { move(s.block.id, to: s.minute, on: key) } }
}

public extension DayClock {
    /// Os minutos deste dia ocupados por um compromisso. O que começou ontem ou termina amanhã conta só a parte de hoje. nil = nenhum.
    func busy(_ start: Date, _ end: Date, on key: DayKey) -> ClosedRange<Int>? {
        let from = max(start, date(key, minute: Self.cutoffMinute)), until = min(end, date(adding(1, to: key), minute: Self.cutoffMinute))
        guard from < until else { return nil }
        let m = minute(of: from)
        return m...m + Int(until.timeIntervalSince(from) / 60)
    }
}

/// Uma linha para cada: "Treino às 18:30".
public func shiftsText(_ list: [Shift]) -> String { list.map { "\($0.block.title) às \(hhmm($0.minute))" }.joined(separator: "\n") }
