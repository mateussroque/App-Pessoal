import EventKit
import Observation
import RotinaCore
import SwiftUI

/// Compromissos do Calendário do iPhone, somente leitura.
@MainActor @Observable
final class CalendarService {
    static let shared = CalendarService()

    struct Event: Identifiable, Equatable {
        var id: String
        var title: String
        var start: Date
        var end: Date
        var allDay: Bool
        var color: Color
    }

    private(set) var events: [Event] = []
    @ObservationIgnored private let store = EKEventStore()

    func requestAccess() async -> Bool { (try? await store.requestFullAccessToEvents()) ?? false }

    func load(_ day: DayKey, _ clock: DayClock, enabled: Bool) {
        guard enabled, EKEventStore.authorizationStatus(for: .event) == .fullAccess else { events = []; return }
        // O dia vai das 04:00 às 04:00; um evento de dia inteiro vale pela data.
        let date = clock.midnight(day)
        let start = clock.date(day, minute: DayClock.cutoffMinute), end = clock.date(clock.adding(1, to: day), minute: DayClock.cutoffMinute)
        events = store.events(matching: store.predicateForEvents(withStart: date, end: end, calendars: nil))
            .filter { $0.status != .canceled && ($0.isAllDay ? $0.startDate <= date && $0.endDate > date : $0.startDate < end && $0.endDate > start) }
            .map { Event(id: "\($0.calendarItemIdentifier)-\($0.startDate.timeIntervalSince1970)", title: $0.title ?? "Sem título",
                         start: $0.startDate, end: $0.endDate, allDay: $0.isAllDay, color: Color(cgColor: $0.calendar.cgColor)) }
    }

    /// Compromisso que bate com o horário do bloco, se houver.
    func conflict(_ start: Date, _ end: Date) -> Event? {
        events.first { !$0.allDay && $0.start < end && start < $0.end }
    }
}
