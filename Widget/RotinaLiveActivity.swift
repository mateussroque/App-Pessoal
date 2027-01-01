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
                    Image(systemName: s.category.symbol).font(.title2).foregroundStyle(s.category.tint).padding(.leading, 6)
                }
                DynamicIslandExpandedRegion(.trailing) {
                    Countdown(s: s, stale: stale).font(.title3.bold()).foregroundStyle(s.category.tint).frame(maxWidth: 92, alignment: .trailing)
                        .padding(.trailing, 10).padding(.top, 2) // o canto da Ilha corta o que encosta nele
                }
                DynamicIslandExpandedRegion(.center) {
                    VStack(spacing: 0) {
                        Text(s.title).font(.headline).lineLimit(1)
                        Text(s.caption(stale)).font(.caption).foregroundStyle(.secondary).lineLimit(1).minimumScaleFactor(0.8)
                    }
                }
                DynamicIslandExpandedRegion(.bottom) { Controls(s: s, stale: stale).padding(.top, 6) }
            } compactLeading: {
                Image(systemName: s.category.symbol).foregroundStyle(s.category.tint)
            } compactTrailing: {
                Countdown(s: s, stale: stale).font(.caption.bold()).foregroundStyle(s.category.tint).frame(maxWidth: 52)
            } minimal: {
                if s.mode == .session, s.pausedRemaining == nil, !stale, s.end > .now {
                    ProgressView(timerInterval: s.start...s.end, countsDown: false) { EmptyView() } currentValueLabel: {
                        Image(systemName: s.category.symbol).font(.caption2.bold())
                    }
                    .progressViewStyle(.circular).tint(s.category.tint)
                } else {
                    Image(systemName: s.category.symbol).foregroundStyle(s.category.tint)
                }
            }
            .keylineTint(s.category.tint)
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
            if pausedRemaining != nil { return restEnd == nil ? "Pausado" : stale ? "A pausa acabou" : "Pausa" }
            if restEnd != nil { return stale ? "Próxima série" : "Descanso" }
            return stale || end <= .now ? "Tempo concluído" : step ?? joined("Até \(end.hhmm)")
        // Textos que continuam verdadeiros mesmo horas depois, sem o app rodar.
        case .current: return stale ? "Terminou às \(end.hhmm). Conseguiu?" : also == nil ? "Agora, até \(end.hhmm)" : joined("Até \(end.hhmm)")
        case .upcoming: return stale ? "Começou às \(start.hhmm)" : also == nil ? "Próximo, às \(start.hhmm)" : joined("Às \(start.hhmm)")
        }
    }

    private func joined(_ text: String) -> String { also.map { "\(text) · \($0)" } ?? text }
}

private struct Countdown: View {
    var s: RotinaActivity.ContentState
    var stale: Bool

    var body: some View {
        if s.mode != .session {
            // Hora fixa: contagem na Ilha é só para o timer em andamento.
            Text(s.start.hhmm).monospacedDigit()
        } else if let p = s.pausedRemaining, stale || s.restEnd == nil {
            Text(clockText(p)).monospacedDigit()
        } else if let target, target > .now {
            Text(timerInterval: Date.now...target, countsDown: true, showsHours: true)
                .monospacedDigit().multilineTextAlignment(.trailing).lineLimit(1).minimumScaleFactor(0.7)
        } else {
            Image(systemName: "checkmark")
        }
    }

    private var target: Date? {
        guard stale else { return s.restEnd ?? s.end }
        return s.restEnd == nil ? nil : s.end
    }
}

private struct Controls: View {
    var s: RotinaActivity.ContentState
    var stale: Bool

    var body: some View {
        HStack(spacing: 8) {
            if s.mode == .session {
                let over = s.pausedRemaining == nil && (s.end <= .now || (stale && s.restEnd == nil))
                let training = s.category == .treino && s.pausedRemaining == nil
                if training {
                    pill("Descanso", "figure.cooldown", SessionIntent(.rest))
                } else if over {
                    pill("+5 min", "plus", SessionIntent(.extend))
                }
                if !over {
                    pill(s.pausedRemaining == nil ? "Pausar" : "Continuar", s.pausedRemaining == nil ? "pause.fill" : "play.fill", SessionIntent(s.pausedRemaining == nil ? .pause : .resume))
                }
                // No meio do treino, um toque errado encerraria tudo: Concluir só aparece no fim ou em pausa.
                if !training || over { pill("Concluir", "checkmark", SessionIntent(.finish)).tint(training ? .gray : s.category.tint) }
            } else {
                let progress = "\(litros(s.waterMl)) de \(litros(s.waterGoalMl))"
                let alone = s.blockID == nil || !(s.category.hasTimer || s.mode == .current || stale)
                Button(intent: LogWaterIntent()) {
                    Label(alone ? "+\(s.cupMl) ml  ·  \(progress)" : progress, systemImage: "drop.fill").frame(maxWidth: .infinity)
                }
                .tint(.agua)
                .accessibilityLabel("Registrar um copo de água")
                if let id = s.blockID {
                    if s.category.hasTimer, s.quiet == true, let url = URL(string: "rotinapessoal://iniciar/\(id)") {
                        Link(destination: url) {
                            Label("Iniciar", systemImage: "play.fill").frame(maxWidth: .infinity).padding(.vertical, 12)
                                .foregroundStyle(s.category.tint).background(s.category.tint.opacity(0.25), in: .capsule)
                        }
                    } else if s.category.hasTimer {
                        pill("Iniciar", "play.fill", StartBlockIntent(id))
                    } else if s.mode == .current || stale {
                        pill("Feito", "checkmark", CompleteBlockIntent(id)) // refeição futura não se marca
                    }
                }
            }
        }
        .font(.subheadline.weight(.semibold))
        .lineLimit(1)
        .minimumScaleFactor(0.8)
        .buttonBorderShape(.capsule)
        .controlSize(.large)
        .tint(s.category.tint)
    }

    private func pill<I: LiveActivityIntent>(_ text: String, _ icon: String, _ intent: I) -> some View {
        Button(intent: intent) { Label(text, systemImage: icon).frame(maxWidth: .infinity) }
    }
}

private struct LockScreen: View {
    var s: RotinaActivity.ContentState
    var stale: Bool
    var body: some View {
        VStack(spacing: 12) {
            HStack(spacing: 12) {
                Image(systemName: s.category.symbol).font(.title2).foregroundStyle(s.category.tint)
                VStack(alignment: .leading, spacing: 2) {
                    Text(s.title).font(.headline).lineLimit(1)
                    Text(s.caption(stale)).font(.subheadline).foregroundStyle(.white.opacity(0.7)).lineLimit(2)
                }
                Spacer()
                Countdown(s: s, stale: stale).font(.title.bold()).frame(maxWidth: 120, alignment: .trailing)
            }
            if s.mode == .session, s.pausedRemaining == nil, !stale, s.end > .now {
                ProgressView(timerInterval: s.start...s.end, countsDown: false) { EmptyView() } currentValueLabel: { EmptyView() }
                    .tint(s.category.tint)
            }
            Controls(s: s, stale: stale)
        }
        .foregroundStyle(.white)
    }
}
