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
        let start = clock.midnight(day)
        let end = clock.calendar.date(byAdding: .day, value: 1, to: start)!
        events = store.events(matching: store.predicateForEvents(withStart: start, end: end, calendars: nil))
            .filter { $0.status != .canceled }
            .map { Event(id: "\($0.calendarItemIdentifier)-\($0.startDate.timeIntervalSince1970)", title: $0.title ?? "Sem título",
                         start: $0.startDate, end: $0.endDate, allDay: $0.isAllDay, color: Color(cgColor: $0.calendar.cgColor)) }
    }

    /// Compromisso que bate com o horário do bloco, se houver.
    func conflict(_ start: Date, _ end: Date) -> Event? {
        events.first { !$0.allDay && $0.start < end && start < $0.end }
    }
}
