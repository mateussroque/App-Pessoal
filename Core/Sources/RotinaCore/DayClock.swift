import Foundation

/// Dia lógico no formato "yyyy-MM-dd" (a ordem alfabética é a cronológica).
public typealias DayKey = String

/// O dia do app vira às 04:00, não à meia-noite: o que é feito de madrugada
/// ainda conta para o dia anterior.
public struct DayClock {
    public static let cutoffMinute = 240
    public var calendar: Calendar

    public init(timeZone: TimeZone = .current) {
        var c = Calendar(identifier: .gregorian)
        c.timeZone = timeZone
        calendar = c
    }

    public func key(for date: Date) -> DayKey {
        let shifted = date.addingTimeInterval(-Double(Self.cutoffMinute) * 60)
        return format(shifted)
    }

    /// Momento exato de um horário (minutos desde 00:00) dentro do dia lógico.
    public func date(_ key: DayKey, minute: Int) -> Date {
        let base = midnight(key)
        let day = minute < Self.cutoffMinute ? calendar.date(byAdding: .day, value: 1, to: base)! : base
        return calendar.date(bySettingHour: minute / 60, minute: minute % 60, second: 0, of: day) ?? day
    }

    public func weekday(_ key: DayKey) -> Int { calendar.component(.weekday, from: midnight(key)) }

    public func adding(_ days: Int, to key: DayKey) -> DayKey {
        format(calendar.date(byAdding: .day, value: days, to: midnight(key))!)
    }

    /// Posição do horário dentro do dia lógico (00:30 vem depois de 23:00).
    public static func order(_ minute: Int) -> Int {
        minute < cutoffMinute ? minute + 1440 : minute
    }

    public func minute(of date: Date) -> Int {
        calendar.component(.hour, from: date) * 60 + calendar.component(.minute, from: date)
    }

    /// Próxima hora cheia ainda neste dia. nil = o dia está virando.
    public func nextHour(after date: Date) -> Int? {
        let next = (minute(of: date) / 60 + 1) * 60
        return next == Self.cutoffMinute ? nil : next % 1440
    }

    public func midnight(_ key: DayKey) -> Date {
        let p = key.split(separator: "-").compactMap { Int($0) }
        guard p.count == 3,
              let d = calendar.date(from: DateComponents(year: p[0], month: p[1], day: p[2])) else {
            return calendar.startOfDay(for: Date())
        }
        return d
    }

    private func format(_ date: Date) -> DayKey {
        let c = calendar.dateComponents([.year, .month, .day], from: date)
        return String(format: "%04d-%02d-%02d", c.year!, c.month!, c.day!)
    }
}

/// 1 = domingo.
public func shortWeekday(_ wd: Int) -> String { ["", "Dom", "Seg", "Ter", "Qua", "Qui", "Sex", "Sáb"][wd] }

public func hhmm(_ minute: Int) -> String {
    String(format: "%02d:%02d", minute / 60, minute % 60)
}

public func litros(_ ml: Int) -> String {
    guard ml >= 1000 else { return "\(ml) ml" }
    var text = String(format: "%.2f", Double(ml) / 1000)
    while text.hasSuffix("0") { text.removeLast() }
    if text.hasSuffix(".") { text.removeLast() }
    return text.replacingOccurrences(of: ".", with: ",") + " L"
}
