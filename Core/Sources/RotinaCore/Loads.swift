import Foundation

// Carga de cada exercício. Mesmas regras de kotlin/core (Cargas.kt).

public let loadStep = 2500
public let maxLoad = 500_000

/// "Supino reto 4x10" = "supino reto": mudar as séries não perde o histórico. nil = não é exercício de séries.
public func exerciseName(_ step: String) -> String? {
    guard let series = step.firstMatch(of: #/\d+\s*[xX×]\s*\d+/#) else { return nil }
    // "Supino 4x10" ou "4x10 supino".
    return [step[..<series.range.lowerBound], step[series.range.upperBound...]]
        .map { $0.trimmingCharacters(in: CharacterSet(charactersIn: " \t\u{a0}-–—:•·,.")).lowercased() }.first { !$0.isEmpty }
}

public func kgText(_ grams: Int) -> String {
    let decimal = grams % 1000 / 100
    return "\(grams / 1000)\(decimal == 0 ? "" : ",\(decimal)") kg"
}

/// Da primeira à última carga nas últimas quatro semanas.
public struct LoadProgress: Equatable, Identifiable, Sendable {
    public var name: String
    public var first: Int
    public var last: Int
    public var id: String { name }
}

public extension AppData {
    /// A carga usada em `key` ou, sem ela, a última antes.
    func lastLoad(_ exercise: String, on key: DayKey) -> Int? {
        days[key]?.loads[exercise] ?? days.filter { $0.key < key && $0.value.loads[exercise] != nil }.max { $0.key < $1.key }?.value.loads[exercise]
    }

    /// 0 = tira a carga do dia.
    mutating func setLoad(_ exercise: String, _ grams: Int, on key: DayKey) {
        days[key, default: DayLog()].loads[exercise] = grams <= 0 ? nil : min(grams, maxLoad)
    }

    func loadProgress(_ now: Date, _ clock: DayClock) -> [LoadProgress] {
        let today = clock.key(for: now)
        let logs = (0..<rhythmDays).reversed().compactMap { days[clock.adding(-$0, to: today)]?.loads }
        return Set(logs.flatMap(\.keys)).sorted().map { name in
            let used = logs.compactMap { $0[name] }
            return LoadProgress(name: name.prefix(1).uppercased() + name.dropFirst(), first: used[0], last: used[used.count - 1])
        }
    }
}
