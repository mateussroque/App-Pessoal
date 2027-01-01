import Foundation

/// Feriado nacional, mais Carnaval e Corpus Christi, que muitas empresas dão. Calculado no aparelho, para qualquer ano.
public func holiday(_ key: DayKey, _ clock: DayClock) -> String? {
    let parts = key.split(separator: "-").compactMap { Int($0) }
    guard parts.count == 3 else { return nil }
    switch (parts[1], parts[2]) {
    case (1, 1): return "Ano-Novo"
    case (4, 21): return "Tiradentes"
    case (5, 1): return "Dia do Trabalho"
    case (9, 7): return "Independência"
    case (10, 12): return "Nossa Senhora Aparecida"
    case (11, 2): return "Finados"
    case (11, 15): return "Proclamação da República"
    case (11, 20): return "Consciência Negra"
    case (12, 25): return "Natal"
    default: break
    }
    let easter = easter(parts[0])
    return [(-48, "Carnaval"), (-47, "Carnaval"), (-2, "Sexta-feira Santa"), (60, "Corpus Christi")].first { clock.adding($0.0, to: easter) == key }?.1
}

/// Domingo de Páscoa no calendário gregoriano.
private func easter(_ year: Int) -> DayKey {
    let a = year % 19, b = year / 100, c = year % 100
    let h = (19 * a + b - b / 4 - (b - (b + 8) / 25 + 1) / 3 + 15) % 30
    let l = (32 + 2 * (b % 4) + 2 * (c / 4) - h - c % 4) % 7
    let n = h + l - 7 * ((a + 11 * h + 22 * l) / 451) + 114
    return String(format: "%04d-%02d-%02d", year, n / 31, n % 31 + 1)
}

/// O trabalho de um feriado, que sai ou volta com um toque.
public struct HolidayOffer: Equatable, Sendable {
    public var name: String
    public var blocks: [UUID]
    /// O trabalho já saiu: o toque o traz de volta.
    public var removed: Bool
}

public extension AppData {
    /// nil = não é feriado, é folga ou não há trabalho em aberto. O que já foi marcado, ou está no timer, fica.
    func holidayOffer(on key: DayKey, _ clock: DayClock) -> HolidayOffer? {
        let log = log(key)
        guard !log.off, let name = holiday(key, clock) else { return nil }
        let work = blocks(on: key, clock).filter { $0.category.id == Category.trabalho.id && log.status[$0.id] == nil && session?.blockID != $0.id }
        if !work.isEmpty { return HolidayOffer(name: name, blocks: work.map(\.id), removed: false) }
        let gone = blocks.filter { log.removed.contains($0.id) }
        return gone.isEmpty ? nil : HolidayOffer(name: name, blocks: gone.map(\.id), removed: true)
    }

    /// Tira blocos só deste dia: não avisam e não contam, ao contrário de pular. A rotina da semana não muda.
    mutating func setRemoved(_ ids: [UUID], _ removed: Bool, on key: DayKey) {
        if removed { days[key, default: DayLog()].removed.formUnion(ids) } else { days[key]?.removed.subtract(ids) }
    }
}
