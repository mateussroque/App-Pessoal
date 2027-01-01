import RotinaCore
import SwiftUI

/// Presente em todas as abas, como o mini-player do Música: o que está
/// acontecendo, a ação principal e a água, sempre ao alcance do polegar.
struct NowAccessory: ViewModifier {
    func body(content: Content) -> some View {
        if #available(iOS 26, *) {
            content
                .tabViewBottomAccessory { NowBar() }
                .tabBarMinimizeBehavior(.onScrollDown)
        } else {
            content
        }
    }
}

extension View {
    /// Antes do iOS 26 não há acessório de abas: cada tela recebe a barra na própria base.
    @ViewBuilder func nowBarInset() -> some View {
        if #available(iOS 26, *) {
            self
        } else {
            safeAreaInset(edge: .bottom, spacing: 0) {
                NowBar().frame(height: 56).background(.regularMaterial, in: .capsule)
                    .padding(.horizontal, 12).padding(.bottom, 8)
            }
        }
    }
}

struct NowBar: View {
    @Environment(Store.self) private var store
    @Environment(Router.self) private var router

    var body: some View {
        TimelineView(.periodic(from: .now, by: store.data.session == nil ? 20 : 1)) { _ in
            let now = Date()
            HandRow {
                Button {
                    if store.data.session == nil, let (b, _) = block(now) { router.sheet = .block(b.id, store.today) } else { router.sheet = .focus }
                } label: { info(now).contentShape(.rect) }
                    .buttonStyle(.plain)
                    .accessibilityHint("Abre os detalhes")
            } target: {
                HStack(spacing: 4) {
                    mainAction(now)
                    WaterButton()
                }
            }
            .padding(.horizontal, 10)
        }
    }

    private func statusText(_ s: ActiveSession, _ now: Date) -> String {
        let left = clockText(s.remaining(now))
        if let end = s.breakEndsAt, end > now { return "Pausa, \(clockText(end.timeIntervalSince(now)))" }
        if s.isPaused { return "Pausado, \(left)" }
        if s.isOver(now) { return "Tempo concluído" }
        if let rest = s.restEndsAt, rest > now { return "Descanso, \(clockText(rest.timeIntervalSince(now)))" }
        return joined(left, now)
    }

    /// "Até 09:50 · com Café da manhã"
    private func joined(_ text: String, _ now: Date) -> String {
        store.data.alongside(now, store.clock).map { "\(text) · \($0)" } ?? text
    }

    private func detail(_ b: RoutineBlock, _ isNow: Bool, _ now: Date) -> String {
        let time = hhmm(isNow ? (b.startMinute + b.durationMinutes) % 1440 : b.startMinute)
        if store.data.alongside(now, store.clock) == nil { return isNow ? "Agora, até \(time)" : "Próximo, às \(time)" }
        return joined(isNow ? "Até \(time)" : "Às \(time)", now)
    }

    private func info(_ now: Date) -> some View {
        HStack(spacing: 10) {
            if let s = store.data.session {
                ZStack {
                    Ring(value: s.elapsed(now) / s.plannedSeconds, color: s.category.tint, width: 3.5)
                    Image(systemName: s.category.symbol).font(.caption.weight(.bold)).foregroundStyle(s.category.tint)
                }
                .frame(width: 32, height: 32)
                texts(s.title, statusText(s, now))
            } else if let (b, isNow) = block(now) {
                Image(systemName: b.category.symbol).font(.callout.weight(.semibold)).foregroundStyle(b.category.tint).frame(width: 32, height: 32)
                texts(b.title, detail(b, isNow, now))
            } else {
                Image(systemName: "timer").font(.callout.weight(.semibold)).foregroundStyle(.tint).frame(width: 32, height: 32)
                texts("Foco livre", store.data.log(store.today).off ? "Hoje é folga" : "Nada mais na rotina de hoje")
            }
            Spacer(minLength: 0)
        }
        .accessibilityElement(children: .combine)
    }

    private func texts(_ title: String, _ detail: String) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(title).font(.subheadline.weight(.semibold)).lineLimit(1)
            Text(detail).font(.caption).foregroundStyle(.secondary).monospacedDigit().lineLimit(1)
        }
    }

    @ViewBuilder private func mainAction(_ now: Date) -> some View {
        if let s = store.data.session {
            if s.isOver(now) {
                icon("checkmark", "Concluir \(s.title)") { act(.finish) }
            } else {
                icon(s.isPaused ? "play.fill" : "pause.fill", s.isPaused ? "Continuar" : "Pausar") { act(.togglePause) }
            }
        } else if let (b, isNow) = block(now) {
            if b.category.hasTimer {
                icon("play.fill", "Iniciar \(b.title)") {
                    store.apply { d, now, clock in d.startSession(block: b, now, clock) }
                    FocusMode.shared.follow()
                    router.sheet = .focus
                }
            } else if isNow { // refeição futura não se marca por engano
                icon("checkmark", "Marcar \(b.title) como feito") { Task { await Actions.complete(b.id) } }
            }
        } else {
            icon("play.fill", "Escolher foco livre") { router.sheet = .focus }
        }
    }

    private func act(_ a: SessionAction) { Task { await Actions.session(a); FocusMode.shared.follow() } }

    private func block(_ now: Date) -> (RoutineBlock, Bool)? {
        if let b = store.data.currentBlock(now, store.clock) { return (b, true) }
        return store.data.nextBlock(now, store.clock).map { ($0, false) }
    }

    private func icon(_ name: String, _ label: String, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: name).font(.title3.weight(.semibold))
                .contentTransition(.symbolEffect(.replace))
                .frame(width: 44, height: 44).contentShape(.rect)
        }
        .buttonStyle(.plain)
        .accessibilityLabel(label)
    }
}

/// Toque soma um copo; segurar abre outras quantidades e desfazer.
struct WaterButton: View {
    @Environment(Store.self) private var store
    var body: some View {
        let cup = store.data.settings.cupMl
        let log = store.data.log(store.today)
        Menu {
            Button("Desfazer último copo", systemImage: "arrow.uturn.backward", role: .destructive) {
                store.apply { d, now, clock in d.undoWater(now, clock) }
            }.disabled(log.water.isEmpty)
            ForEach([750, 500, 350, 200].filter { $0 != cup }, id: \.self) { ml in
                Button("Somar \(ml) ml", systemImage: "drop") { add(ml) }
            }
        } label: {
            ZStack {
                Ring(value: Double(log.waterMl) / Double(max(1, store.data.settings.waterGoalMl)), color: .agua, width: 3)
                Image(systemName: "drop.fill").font(.footnote).foregroundStyle(Color.agua)
                    .symbolEffect(.bounce, value: log.water.count)
            }
            .frame(width: 34, height: 34)
            .frame(width: 44, height: 44).contentShape(.rect)
        } primaryAction: { add(cup) }
        .buttonStyle(.plain)
        .sensoryFeedback(.success, trigger: log.water.count) { $1 > $0 }
        .accessibilityLabel("Registrar \(cup) mililitros de água")
        .accessibilityValue("\(litros(log.waterMl)) de \(litros(store.data.settings.waterGoalMl))")
    }
    private func add(_ ml: Int) { store.apply { d, now, clock in d.addWater(ml, now, clock) } }
}
