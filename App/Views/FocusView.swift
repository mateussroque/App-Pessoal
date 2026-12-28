import RotinaCore
import SwiftUI

struct FocusView: View {
    @Environment(Store.self) private var store
    var body: some View {
        if let s = store.data.session { RunningView(session: s) } else { FocusSetup() }
    }
}

private struct FocusSetup: View {
    @Environment(Store.self) private var store
    @State private var category = RotinaCore.Category.estudo
    @State private var minutes = 25

    var body: some View {
        let pending = store.data.blocks(on: store.today, store.clock)
            .filter { $0.category.hasTimer && store.data.status($0.id, on: store.today) == nil }
        NavigationStack {
            List {
                if !pending.isEmpty {
                    Section("Da sua rotina") {
                        ForEach(pending) { b in
                            Button { store.apply { d, now, clock in d.startSession(block: b, now, clock) } } label: {
                                HStack(spacing: 12) {
                                    CategoryBadge(category: b.category)
                                    VStack(alignment: .leading) {
                                        Text(b.title).font(.body.weight(.semibold)).foregroundStyle(Color.primary)
                                        Text("\(b.durationMinutes) min").font(.subheadline).foregroundStyle(.secondary)
                                    }
                                    Spacer()
                                    Image(systemName: "play.circle.fill").font(.title).foregroundStyle(b.category.color)
                                }
                            }
                            .accessibilityLabel("Iniciar \(b.title), \(b.durationMinutes) minutos")
                        }
                    }
                }
            }
            .overlay {
                if pending.isEmpty {
                    ContentUnavailableView("Foco livre", systemImage: "timer", description: Text("Escolha o tipo e o tempo aqui embaixo."))
                }
            }
            .navigationTitle("Foco")
            .navigationBarTitleDisplayMode(.inline)
            .safeAreaInset(edge: .bottom, spacing: 0) {
                VStack(spacing: 10) {
                    HStack(spacing: 8) {
                        ForEach(RotinaCore.Category.allCases.filter(\.hasTimer), id: \.self) { c in
                            chip(c.label, c == category, c.color) { category = c }
                        }
                    }
                    HStack(spacing: 8) {
                        ForEach([15, 25, 50, 90], id: \.self) { m in
                            chip("\(m) min", m == minutes, category.color) { minutes = m }
                        }
                    }
                    Button {
                        let c = category, m = minutes
                        store.apply { d, now, clock in d.startSession(title: c.label, category: c, minutes: m, now, clock) }
                    } label: { Label("Iniciar \(minutes) min", systemImage: "play.fill") }
                        .buttonStyle(BigButtonStyle(color: category.color))
                }
                .padding(.horizontal, 16).padding(.vertical, 10).background(.bar)
            }
        }
    }

    private func chip(_ text: String, _ on: Bool, _ color: Color, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(text).font(.subheadline.weight(.semibold)).lineLimit(1).minimumScaleFactor(0.8)
                .frame(maxWidth: .infinity, minHeight: 46)
                .foregroundStyle(on ? Color.white : Color.primary)
                .background(on ? AnyShapeStyle(color) : AnyShapeStyle(Color(.tertiarySystemFill)), in: .rect(cornerRadius: 14))
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(on ? .isSelected : [])
    }
}

private struct RunningView: View {
    @Environment(Store.self) private var store
    @State private var confirmDiscard = false
    var session: ActiveSession

    var body: some View {
        let color = session.category.color
        TimelineView(.periodic(from: .now, by: 1)) { _ in
            let now = Date()
            let over = session.isOver(now)
            let rest = session.restEndsAt.flatMap { $0 > now ? $0 : nil }
            VStack(spacing: 0) {
                ScrollView {
                    VStack(spacing: 24) {
                        Label(session.title, systemImage: session.category.icon)
                            .font(.title2.bold()).foregroundStyle(color).padding(.top, 24)
                        ZStack {
                            Ring(value: session.elapsed(now) / session.plannedSeconds, color: color, width: 14)
                            VStack(spacing: 4) {
                                Text(clockText(rest?.timeIntervalSince(now) ?? session.remaining(now)))
                                    .font(.system(size: 60, weight: .bold, design: .rounded)).monospacedDigit()
                                    .minimumScaleFactor(0.6).lineLimit(1)
                                Text(rest != nil ? "descanso" : over ? "tempo concluído" : session.isPaused ? "pausado"
                                    : "termina às \(session.endDate.hhmm)")
                                    .font(.subheadline).foregroundStyle(.secondary)
                            }
                            .padding(24)
                        }
                        .frame(width: 250, height: 250)
                        steps
                    }
                    .frame(maxWidth: .infinity).padding(.horizontal, 16)
                }
                controls(color, over: over)
            }
        }
        .confirmationDialog("Encerrar sem marcar como feito?", isPresented: $confirmDiscard, titleVisibility: .visible) {
            Button("Encerrar", role: .destructive) { store.apply { d, now, clock in d.endSession(completed: false, now, clock) } }
        } message: { Text("O tempo já feito continua no seu histórico.") }
    }

    @ViewBuilder private var steps: some View {
        if let id = session.blockID, let b = store.data.blocks.first(where: { $0.id == id }), !b.steps.isEmpty {
            let key = store.clock.key(for: session.startedAt)
            let done = store.data.log(key).stepsDone[id] ?? []
            VStack(spacing: 0) {
                ForEach(Array(b.steps.enumerated()), id: \.offset) { i, step in
                    HandRow {
                        Text(step).strikethrough(done.contains(i)).foregroundStyle(done.contains(i) ? .secondary : .primary)
                            .frame(maxWidth: .infinity, alignment: .leading)
                    } target: {
                        CheckButton(label: step, done: done.contains(i), color: b.category.color) {
                            store.apply { d, _, _ in d.toggleStep(id, i, on: key) }
                        }
                    }
                }
            }
            .padding(.horizontal, 14)
            .background(Color(.secondarySystemBackground), in: .rect(cornerRadius: 18))
        }
    }

    private func controls(_ color: Color, over: Bool) -> some View {
        VStack(spacing: 10) {
            HStack(spacing: 10) {
                Button { confirmDiscard = true } label: { Image(systemName: "xmark") }
                    .buttonStyle(BigButtonStyle(color: .gray, filled: false)).frame(width: 64)
                    .accessibilityLabel("Encerrar sem marcar")
                if session.category == .treino, !over, !session.isPaused {
                    Button { act(.rest) } label: { Text("Descanso 60s") }.buttonStyle(BigButtonStyle(color: color, filled: false))
                }
                Button { act(.extend) } label: { Text("+5 min") }.buttonStyle(BigButtonStyle(color: color, filled: false))
                if !over {
                    Button { act(.togglePause) } label: { Image(systemName: session.isPaused ? "play.fill" : "pause.fill") }
                        .buttonStyle(BigButtonStyle(color: color, filled: false))
                        .accessibilityLabel(session.isPaused ? "Continuar" : "Pausar")
                }
            }
            Button { act(.finish) } label: { Label("Concluir", systemImage: "checkmark") }.buttonStyle(BigButtonStyle(color: color))
        }
        .padding(.horizontal, 16).padding(.vertical, 10).background(.bar)
    }

    private func act(_ a: SessionAction) { Task { await Actions.session(a) } }
}
