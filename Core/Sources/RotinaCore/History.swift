import Foundation

// Ver e corrigir um dia que já passou. Mesmas regras de kotlin/core (Historico.kt).

public extension AppData {
    /// O plano daquele dia, como ficou guardado: mudar a rotina depois não altera.
    func pastBlocks(_ key: DayKey) -> [RoutineBlock] {
        let log = log(key)
        return blocks.filter { log.plannedIDs.contains($0.id) }.map { b in
            var b = b
            b.startMinute = log.moves[b.id] ?? b.startMinute
            return b
        }.sorted { (DayClock.order($0.startMinute), -$0.durationMinutes, $0.title) < (DayClock.order($1.startMinute), -$1.durationMinutes, $1.title) }
    }

    /// Um copo que ficou sem anotar. Sem saber a hora, conta a partir do meio-dia.
    mutating func addForgottenWater(_ ml: Int, on key: DayKey, _ clock: DayClock) {
        guard ml > 0 else { return }
        let noon = clock.date(key, minute: 12 * 60)
        let last = max(log(key).water.last?.at ?? noon, noon)
        days[key, default: DayLog()].water.append(WaterEntry(ml: ml, at: last.addingTimeInterval(1)))
    }

    mutating func removeWater(on key: DayKey) { _ = days[key]?.water.popLast() }
}
