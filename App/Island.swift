import ActivityKit
import Foundation
import RotinaCore
import UIKit

/// Uma única atividade na Ilha: a sessão em andamento tem prioridade; sem sessão,
/// mostra o bloco atual ou o próximo.
@MainActor
enum Island {
    static func sync(_ data: AppData, _ clock: DayClock, now: Date) async {
        let running = Activity<RotinaActivity>.activities
            .filter { $0.activityState == .active || $0.activityState == .stale }
            .sorted { $0.attributes.startedAt > $1.attributes.startedAt }
        guard let content = content(data, clock, now: now) else {
            for a in running { await a.end(nil, dismissalPolicy: .immediate) }
            return
        }
        // O iOS encerra após 8 h. Com o app aberto, renova antes disso.
        let isOpen = UIApplication.shared.applicationState == .active
        if let a = running.first, !(isOpen && now.timeIntervalSince(a.attributes.startedAt) > 4 * 3600) {
            await a.update(content)
            for old in running.dropFirst() { await old.end(nil, dismissalPolicy: .immediate) }
            return
        }
        guard ActivityAuthorizationInfo().areActivitiesEnabled else { return }
        // Fora do app só funciona vindo de um botão ou da Siri; nos demais casos o iOS recusa.
        if (try? Activity.request(attributes: RotinaActivity(startedAt: now), content: content)) != nil {
            for old in running { await old.end(nil, dismissalPolicy: .immediate) }
        }
    }

    private static func content(_ d: AppData, _ clock: DayClock, now: Date) -> ActivityContent<RotinaActivity.ContentState>? {
        guard d.onboarded else { return nil }
        let water = d.log(clock.key(for: now)).waterMl
        // O passo com tempo próprio acaba sem o app rodar, e a Ilha ficaria nele: só entra o que espera o toque.
        let step = d.stepClock(now, clock)?.total == nil ? d.stepLine(now, clock) : nil
        func state(_ mode: RotinaActivity.ContentState.Mode, _ title: String, _ category: RotinaCore.Category,
                   _ start: Date, _ end: Date, _ id: UUID?) -> RotinaActivity.ContentState {
            .init(mode: mode, title: title, category: category, start: start, end: end, blockID: id?.uuidString,
                  waterMl: water, waterGoalMl: d.settings.waterGoalMl, cupMl: d.settings.cupMl, also: d.alongside(now, clock), step: step,
                  quiet: d.quiet[category.id] != nil)
        }

        if let s = d.session {
            var st = state(.session, s.title, s.category, s.startedAt.addingTimeInterval(s.pausedSeconds), s.endDate, s.blockID)
            if s.isPaused {
                st.pausedRemaining = s.remaining(now)
                st.restEnd = s.breakEndsAt.flatMap { $0 > now ? $0 : nil }
                return .init(state: st, staleDate: st.restEnd, relevanceScore: 100)
            }
            if let r = s.restEndsAt, r > now, r < s.endDate { st.restEnd = r }
            return .init(state: st, staleDate: st.restEnd ?? s.endDate, relevanceScore: 100)
        }

        guard d.settings.islandDay else { return nil }
        let key = clock.key(for: now)
        func range(_ b: RoutineBlock) -> (Date, Date) {
            let start = clock.date(key, minute: b.startMinute)
            return (start, start.addingTimeInterval(Double(b.durationMinutes) * 60))
        }
        if let b = d.currentBlock(now, clock) {
            let (s, e) = range(b)
            return .init(state: state(.current, b.title, b.category, s, e, b.id), staleDate: e, relevanceScore: 50)
        }
        if let b = d.nextBlock(now, clock) {
            let (s, e) = range(b)
            return .init(state: state(.upcoming, b.title, b.category, s, e, b.id), staleDate: s, relevanceScore: 50)
        }
        return nil
    }
}
