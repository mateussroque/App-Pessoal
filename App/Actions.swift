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

    /// `started` identifica a sessão do aviso: se já for outra, não mexe nela.
    @discardableResult
    static func session(_ action: SessionAction, started: Date? = nil) async -> Bool {
        if let started, abs(store.data.session?.startedAt.timeIntervalSince(started) ?? .infinity) > 1 { return false }
        await store.apply { d, now, clock in
            switch action {
            case .togglePause: d.togglePause(now)
            case .pause: if d.session?.isPaused == false { d.togglePause(now) }
            case .resume: if d.session?.isPaused == true { d.togglePause(now) }
            case .finish: d.endSession(completed: true, now, clock)
            case .extend: d.extendSession(minutes: 5, now)
            case .rest: d.startRest(seconds: d.settings.restSeconds, now)
            case .pauseRound: d.startBreak(now)
            }
        }.value
        return true
    }

    static func quickTimer() async { await store.apply { d, now, clock in d.quickTimer(now, clock) }.value }

    static func start(_ id: UUID) async {
        await store.apply { d, now, clock in
            guard d.session?.blockID != id, let b = d.blocks.first(where: { $0.id == id }) else { return }
            d.startSession(block: b, now, clock)
        }.value
    }

    static func complete(_ id: UUID, _ status: BlockStatus = .done, day: DayKey? = nil) async {
        await store.apply { d, now, clock in
            let key = day ?? clock.key(for: now)
            if d.tasks.contains(where: { $0.id == id }) {
                d.setTask(id, done: true, now, clock)
            } else if status == .done, let s = d.session, s.blockID == id, clock.key(for: s.startedAt) == key {
                d.endSession(completed: true, now, clock)
                d.setStatus(id, .done, on: key) // marcar vale também no meio de um período longo
            } else {
                d.setStatus(id, status, on: key)
            }
        }.value
    }
}
