import Foundation
import RotinaCore

/// Ações disparadas de fora das telas: Ilha, widgets, Siri e notificações.
@MainActor
enum Actions {
    private static var store: Store { .shared }

    static func logWater(_ ml: Int?) async -> String {
        await store.apply { d, now, clock in d.addWater(ml ?? d.settings.cupMl, now, clock) }.value
        let log = store.data.log(store.today)
        let goal = store.data.settings.waterGoalMl
        return log.waterMl >= goal ? "Meta batida: \(litros(log.waterMl)) hoje."
            : "Anotado. \(litros(log.waterMl)) de \(litros(goal))."
    }

    static func session(_ action: SessionAction) async {
        await store.apply { d, now, clock in
            switch action {
            case .togglePause: d.togglePause(now)
            case .finish: d.endSession(completed: true, now, clock)
            case .extend: d.extendSession(minutes: 5, now)
            case .rest: d.startRest(seconds: d.settings.restSeconds, now)
            }
        }.value
    }

    static func complete(_ id: UUID, _ status: BlockStatus = .done, day: DayKey? = nil) async {
        await store.apply { d, now, clock in
            if d.tasks.contains(where: { $0.id == id }) {
                d.setTask(id, done: true, now)
            } else if status == .done, d.session?.blockID == id {
                d.endSession(completed: true, now, clock)
            } else {
                d.setStatus(id, status, on: day ?? clock.key(for: now))
            }
        }.value
    }
}
