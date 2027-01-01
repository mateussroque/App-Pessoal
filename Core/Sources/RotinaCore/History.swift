import Foundation

// Ver e corrigir um dia que já passou. Mesmas regras de kotlin/core (Historico.kt).

public extension AppData {
    /// Os blocos que valiam naquele dia. O que foi apagado depois continua contando, sem nome nem duração.
    func pastBlocks(_ key: DayKey) -> [RoutineBlock] {
        let log = log(key)
        let gone = log.plannedIDs.filter { id in !blocks.contains { $0.id == id } }.map { id in
            var b = RoutineBlock(title: "Bloco apagado", category: .pessoal, startMinute: DayClock.cutoffMinute - 1, durationMinutes: 0)
            b.id = id
            return b
        }
        return (blocks.filter { log.plannedIDs.contains($0.id) } + gone).map { b in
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

    /// Como foi o dia, nas palavras da pessoa. Texto vazio apaga.
    mutating func setNote(_ text: String, on key: DayKey) {
        let text = text.trimmingCharacters(in: .whitespacesAndNewlines)
        if log(key).note != text { days[key, default: DayLog()].note = text }
    }

    /// Os dias com nota antes de `key`, do mais recente para o mais antigo.
    func notes(before key: DayKey) -> [DayKey] { days.filter { $0.key < key && !$0.value.note.isEmpty }.keys.sorted(by: >) }
}
