import Foundation
import RotinaCore
import UserNotifications

/// Agenda a fila calculada pelo ReminderPlanner e trata os botões das notificações.
final class Notifier: NSObject, UNUserNotificationCenterDelegate {
    static let shared = Notifier()
    private var center: UNUserNotificationCenter { .current() }

    private enum Action {
        static let start = "start"
        static let done = "done"
        static let offPlan = "offPlan"
        static let skip = "skip"
        static let snooze = "snooze"
        static let water = "water"
        static let extend = "extend"
        static let pause = "pause"
        static let finish = "finish"
        static let resume = "resume"
        static let later = "later"
    }

    func setUp() {
        center.delegate = self
        func act(_ id: String, _ title: String, _ icon: String, _ options: UNNotificationActionOptions = []) -> UNNotificationAction {
            UNNotificationAction(identifier: id, title: title, options: options, icon: .init(systemImageName: icon))
        }
        func category(_ kind: PlannedNotification.Kind, _ actions: [UNNotificationAction]) -> UNNotificationCategory {
            UNNotificationCategory(identifier: kind.rawValue, actions: actions, intentIdentifiers: [])
        }
        let done = act(Action.done, "Feito", "checkmark")
        let snooze = act(Action.snooze, "Lembrar em 10 min", "clock")
        let later = act(Action.later, "Adiar 30 min", "clock.arrow.circlepath")
        center.setNotificationCategories([
            category(.block, [act(Action.start, "Iniciar timer", "play.fill", .foreground), done, snooze, later]),
            category(.meal, [done, act(Action.offPlan, "Fora do plano", "arrow.triangle.branch"), snooze]),
            category(.check, [done, snooze, later]),
            category(.followUp, [done, later, act(Action.skip, "Pular hoje", "forward.fill")]),
            category(.water, [act(Action.water, "Bebi um copo", "drop.fill")]),
            category(.task, [done, snooze]),
            category(.sessionEnd, [act(Action.finish, "Concluir", "checkmark"), act(Action.extend, "Mais 5 min", "plus")]),
            category(.roundEnd, [act(Action.finish, "Concluir", "checkmark"), act(Action.pause, "Pausa de \(AppData.breakMinutes) min", "cup.and.saucer"), act(Action.extend, "Mais 5 min", "plus")]),
            category(.paused, [act(Action.resume, "Continuar", "play.fill"), act(Action.finish, "Concluir", "checkmark")]),
        ])
    }

    func requestPermission() async -> Bool {
        (try? await center.requestAuthorization(options: [.alert, .sound, .badge])) ?? false
    }

    func isAuthorized() async -> Bool {
        let status = await center.notificationSettings().authorizationStatus
        return status == .authorized || status == .provisional
    }

    func reschedule(_ data: AppData, _ clock: DayClock, now: Date) async {
        let plan = ReminderPlanner.plan(data, clock, now: now, signatureExpiry: SharedGroup.signatureExpiry)
        center.removeAllPendingNotificationRequests()
        for n in plan {
            let c = UNMutableNotificationContent()
            c.title = n.title
            c.body = n.body
            c.sound = n.quiet ? nil : .default
            c.categoryIdentifier = n.kind.rawValue
            c.threadIdentifier = n.kind == .water ? "agua" : "rotina"
            c.userInfo = ["day": n.day, "target": n.target?.uuidString ?? ""]
            if let s = n.session { c.userInfo["session"] = s.timeIntervalSinceReferenceDate }
            let parts = clock.calendar.dateComponents([.year, .month, .day, .hour, .minute, .second], from: n.date)
            try? await center.add(UNNotificationRequest(
                identifier: n.id, content: c, trigger: UNCalendarNotificationTrigger(dateMatching: parts, repeats: false)))
        }
        await clearDelivered(data)
    }

    /// Tira da central o que já foi resolvido.
    private func clearDelivered(_ data: AppData) async {
        let ids = await center.deliveredNotifications().filter { n in
            let info = n.request.content.userInfo
            let day = info["day"] as? String ?? ""
            if n.request.content.categoryIdentifier == PlannedNotification.Kind.water.rawValue {
                return (data.log(day).water.last?.at ?? .distantPast) > n.date
            }
            // Avisos de timer só valem para a sessão atual; o do descanso, só para o último descanso.
            if let started = info["session"] as? Double {
                guard let s = data.session, abs(s.startedAt.timeIntervalSinceReferenceDate - started) < 1 else { return true }
                switch PlannedNotification.Kind(rawValue: n.request.content.categoryIdentifier) {
                case .restEnd: return abs((s.restEndsAt ?? .distantPast).timeIntervalSince(n.date)) > 5
                case .stepEnd: return Date().timeIntervalSince(n.date) > 60
                case .paused: return !s.isPaused
                default: return s.endDate > Date()
                }
            }
            guard let raw = info["target"] as? String, let id = UUID(uuidString: raw) else { return false }
            return data.status(id, on: day) != nil || data.tasks.contains { $0.id == id && $0.doneAt != nil }
        }.map(\.request.identifier)
        center.removeDeliveredNotifications(withIdentifiers: ids)
    }

    // MARK: Delegate

    func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification,
                                withCompletionHandler done: @escaping (UNNotificationPresentationOptions) -> Void) {
        done([.banner, .list, .sound])
    }

    func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse,
                                withCompletionHandler done: @escaping () -> Void) {
        let info = response.notification.request.content.userInfo
        let day = info["day"] as? String ?? ""
        let target = (info["target"] as? String).flatMap(UUID.init(uuidString:))
        let kind = PlannedNotification.Kind(rawValue: response.notification.request.content.categoryIdentifier)
        let action = response.actionIdentifier
        let session = (info["session"] as? Double).map(Date.init(timeIntervalSinceReferenceDate:))
        Task { @MainActor in
            await Self.handle(action, kind, target, day, session)
            done()
        }
    }

    @MainActor
    private static func handle(_ action: String, _ kind: PlannedNotification.Kind?, _ target: UUID?, _ day: DayKey,
                               _ session: Date?) async {
        let store = Store.shared
        // Aviso de bloco de outro dia: iniciar ou adiar mexeria no de hoje.
        if day != store.today, kind != .task, [Action.start, Action.later, Action.snooze].contains(action) {
            Router.shared.tab = .hoje
            return
        }
        switch action {
        case Action.water: _ = await Actions.logWater(nil)
        case Action.extend: await Actions.session(.extend, started: session)
        case Action.pause: await Actions.session(.pauseRound, started: session)
        case Action.resume: await Actions.session(.resume, started: session)
        case Action.finish:
            // Já começou outra sessão: conclui o bloco do aviso, não o atual.
            if await !Actions.session(.finish, started: session), let target { await Actions.complete(target, day: day) }
        case Action.later:
            if let target { await store.apply { d, now, clock in d.postpone(target, by: 30, on: clock.key(for: now), now, clock) }.value }
        case Action.done: if let target { await Actions.complete(target, day: day) }
        case Action.offPlan: if let target { await Actions.complete(target, .offPlan, day: day) }
        case Action.skip: if let target { await Actions.complete(target, .skipped, day: day) }
        case Action.snooze:
            if let target { await store.apply { d, now, clock in d.snooze(target, minutes: 10, on: clock.key(for: now), now) }.value }
        case Action.start:
            if let target {
                await Actions.start(target)
                Router.shared.show(.focus)
                FocusMode.shared.follow()
            }
        case UNNotificationDefaultActionIdentifier:
            switch kind {
            case .sessionEnd, .roundEnd, .restEnd, .stepEnd, .paused: Router.shared.show(.focus)
            case .task: Router.shared.tab = .tarefas
            case .signature: Router.shared.tab = .resumo
            case .block, .meal, .check, .followUp:
                Router.shared.tab = .hoje
                if let target, day == store.today { Router.shared.show(.block(target, day)) }
            default: Router.shared.tab = .hoje
            }
        default: break
        }
    }
}
