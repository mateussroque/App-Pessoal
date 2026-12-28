import ActivityKit
import AppIntents
import RotinaCore
import SwiftUI
import WidgetKit

struct RotinaLiveActivity: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: RotinaActivity.self) { context in
            LockScreen(s: context.state, stale: context.isStale)
                .padding(16)
                .activityBackgroundTint(Color.black.opacity(0.75))
                .activitySystemActionForegroundColor(.white)
                .widgetURL(url(context.state))
        } dynamicIsland: { context in
            let s = context.state, stale = context.isStale
            return DynamicIsland {
                DynamicIslandExpandedRegion(.leading) {
                    Image(systemName: s.category.icon).font(.title2).foregroundStyle(s.category.color).padding(.leading, 6)
                }
                DynamicIslandExpandedRegion(.trailing) {
                    Countdown(s: s, stale: stale).font(.title3.bold()).foregroundStyle(s.category.color).frame(maxWidth: 80, alignment: .trailing)
                }
                DynamicIslandExpandedRegion(.center) {
                    VStack(spacing: 0) {
                        Text(s.title).font(.headline).lineLimit(1)
                        Text(s.caption(stale)).font(.caption).foregroundStyle(.secondary).lineLimit(1)
                    }
                }
                DynamicIslandExpandedRegion(.bottom) { Controls(s: s, stale: stale).padding(.top, 6) }
            } compactLeading: {
                Image(systemName: s.category.icon).foregroundStyle(s.category.color)
            } compactTrailing: {
                Countdown(s: s, stale: stale).font(.caption.bold()).foregroundStyle(s.category.color).frame(maxWidth: 52)
            } minimal: {
                if s.mode == .session, s.pausedRemaining == nil, !stale, s.end > .now {
                    ProgressView(timerInterval: s.start...s.end, countsDown: false) { EmptyView() } currentValueLabel: {
                        Image(systemName: s.category.icon).font(.caption2.bold())
                    }
                    .progressViewStyle(.circular).tint(s.category.color)
                } else {
                    Image(systemName: s.category.icon).foregroundStyle(s.category.color)
                }
            }
            .keylineTint(s.category.color)
            .widgetURL(url(s))
        }
    }

    private func url(_ s: RotinaActivity.ContentState) -> URL? {
        URL(string: s.mode == .session ? "rotinapessoal://foco" : "rotinapessoal://hoje")
    }
}

// `stale` = o horário previsto passou sem o app rodar. É assim que a Ilha troca
// de "Próximo" para "Agora" e de contagem para "Concluído" sozinha.
extension RotinaActivity.ContentState {
    func caption(_ stale: Bool) -> String {
        switch mode {
        case .session:
            if pausedRemaining != nil { return "Pausado" }
            if restEnd != nil { return stale ? "Próxima série" : "Descanso" }
            return stale || end <= .now ? "Tempo concluído" : "Até \(end.hhmm)"
        case .current: return stale ? "Terminou. Conseguiu fazer?" : "Agora, até \(end.hhmm)"
        case .upcoming: return stale ? "Agora, até \(end.hhmm)" : "Próximo, às \(start.hhmm)"
        }
    }
}

private struct Countdown: View {
    var s: RotinaActivity.ContentState
    var stale: Bool

    var body: some View {
        if let p = s.pausedRemaining {
            Text(clockText(p)).monospacedDigit()
        } else if let target, target > .now {
            Text(timerInterval: Date.now...target, countsDown: true, showsHours: true)
                .monospacedDigit().multilineTextAlignment(.trailing)
        } else {
            Image(systemName: s.mode == .upcoming ? "bell.fill" : "checkmark")
        }
    }

    private var target: Date? {
        switch s.mode {
        case .session: stale ? (s.restEnd == nil ? nil : s.end) : (s.restEnd ?? s.end)
        case .current: stale ? nil : s.end
        case .upcoming: stale ? nil : s.start
        }
    }
}

private struct Controls: View {
    var s: RotinaActivity.ContentState
    var stale: Bool

    var body: some View {
        HStack(spacing: 8) {
            if s.mode == .session {
                let over = s.pausedRemaining == nil && (s.end <= .now || (stale && s.restEnd == nil))
                if over {
                    pill("+5 min", "plus", SessionIntent(.extend))
                } else {
                    pill(s.pausedRemaining == nil ? "Pausar" : "Continuar", s.pausedRemaining == nil ? "pause.fill" : "play.fill", SessionIntent(.togglePause))
                    if s.category == .treino, s.pausedRemaining == nil { pill("Descanso", "figure.cooldown", SessionIntent(.rest)) }
                }
                pill("Concluir", "checkmark", SessionIntent(.finish))
            } else {
                Button(intent: LogWaterIntent()) {
                    Label("\(litros(s.waterMl)) de \(litros(s.waterGoalMl))", systemImage: "drop.fill").frame(maxWidth: .infinity)
                }
                .tint(.agua)
                .accessibilityLabel("Registrar um copo de água")
                if let id = s.blockID { pill("Feito", "checkmark", CompleteBlockIntent(id)) }
            }
        }
        .font(.subheadline.weight(.semibold))
        .lineLimit(1)
        .minimumScaleFactor(0.8)
        .buttonBorderShape(.capsule)
        .controlSize(.large)
    }

    private func pill<I: LiveActivityIntent>(_ text: String, _ icon: String, _ intent: I) -> some View {
        Button(intent: intent) { Label(text, systemImage: icon).frame(maxWidth: .infinity) }.tint(s.category.color)
    }
}

private struct LockScreen: View {
    var s: RotinaActivity.ContentState
    var stale: Bool
    var body: some View {
        VStack(spacing: 12) {
            HStack(spacing: 12) {
                Image(systemName: s.category.icon).font(.title2).foregroundStyle(s.category.color)
                VStack(alignment: .leading, spacing: 2) {
                    Text(s.title).font(.headline).lineLimit(1)
                    Text(s.caption(stale)).font(.subheadline).foregroundStyle(.white.opacity(0.7))
                }
                Spacer()
                Countdown(s: s, stale: stale).font(.title.bold()).frame(maxWidth: 120, alignment: .trailing)
            }
            if s.mode == .session, s.pausedRemaining == nil, !stale, s.end > .now {
                ProgressView(timerInterval: s.start...s.end, countsDown: false) { EmptyView() } currentValueLabel: { EmptyView() }
                    .tint(s.category.color)
            }
            Controls(s: s, stale: stale)
        }
        .foregroundStyle(.white)
    }
}
