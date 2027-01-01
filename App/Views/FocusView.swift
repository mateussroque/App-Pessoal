import RotinaCore
import SwiftUI

struct FocusSheet: View {
    @Environment(Store.self) private var store
    @State private var detent = PresentationDetent.medium
    @State private var editing: WorkTask?
    /// A tarefa escolhida. Um timer de outra coisa só termina quando este começar.
    var task: UUID?

    var body: some View {
        let running = store.data.session.flatMap { task == nil || $0.taskID == task ? $0 : nil }
        Group {
            if let running { RunningView(editing: $editing, session: running) } else { FocusSetup(task: store.data.tasks.first { $0.id == task }) }
        }
        .presentationDetents(running == nil ? [.medium] : [.large], selection: $detent)
        .presentationDragIndicator(.visible)
        .sheet(item: $editing) { TaskEditor(task: $0) }
        .onChange(of: running == nil, initial: true) { _, idle in detent = idle ? .medium : .large }
    }
}

private struct FocusSetup: View {
    @Environment(Store.self) private var store
    @State private var category: RotinaCore.Category
    @State private var minutes = 25
    private let task: WorkTask?

    init(task: WorkTask?) {
        self.task = task
        _category = State(initialValue: task == nil ? .estudo : .trabalho)
    }

    var body: some View {
        VStack(spacing: 20) {
            Text(task?.title ?? "Foco livre").font(.headline).lineLimit(2).multilineTextAlignment(.center).padding(.top, 24)
            LabeledContent("Atividade") {
                Picker("Atividade", selection: $category) {
                    ForEach(store.data.allActivities.filter(\.hasTimer)) { Label($0.label, systemImage: $0.symbol).tag($0) }
                }
                .pickerStyle(.menu)
            }
            if let goal = store.data.goals[category.id] {
                Text("\(goalText(store.data.weekMinutes(category, Date(), store.clock), goal)) nesta semana").font(.subheadline).foregroundStyle(.secondary)
            }
            Picker("Duração", selection: $minutes) {
                ForEach(Array(stride(from: 5, through: 180, by: 5)), id: \.self) { Text("\($0) min").tag($0) }
            }
            .pickerStyle(.wheel)
            .frame(maxHeight: .infinity)
            Button {
                let c = category, m = minutes
                store.apply { d, now, clock in
                    if let task { d.startSession(task: task, category: c, minutes: m, now, clock) } else { d.startSession(title: c.label, category: c, minutes: m, now, clock) }
                }
                FocusMode.shared.follow()
            } label: { WideLabel(text: "Iniciar", icon: "play.fill") }
                .primaryAction()
        }
        .padding(.horizontal, 20)
        .padding(.bottom, 12)
    }
}

private struct RunningView: View {
    @Environment(Store.self) private var store
    @Environment(\.dismiss) private var dismiss
    @Environment(\.dynamicTypeSize) private var typeSize
    @State private var confirmDiscard = false
    @State private var loading: Exercise?
    /// A folha do editor é de quem está por fora: o timer pode acabar no meio da edição.
    @Binding var editing: WorkTask?
    private struct Exercise: Identifiable { var id: String; var day: DayKey }
    var session: ActiveSession

    var body: some View {
        TimelineView(.periodic(from: .now, by: 1)) { _ in
            let now = Date()
            let over = session.isOver(now)
            let rest = session.restEndsAt.flatMap { $0 > now ? $0 : nil }
            ScrollView {
                VStack(spacing: 28) {
                    VStack(spacing: 4) {
                        HStack(spacing: 8) {
                            Image(systemName: session.category.symbol).foregroundStyle(session.category.tint)
                            Text(session.title)
                        }
                        .font(.title3.weight(.semibold))
                        if !over { QuietChip(session: session) }
                    }
                    .padding(.top, 36)
                    dial(now, over: over, rest: rest)
                    steps(now, over: over)
                    if let task = store.data.tasks.first(where: { $0.id == session.taskID }) {
                        VStack(spacing: 0) {
                            TaskRow(task: task, showsDay: false, edit: { editing = $0 }).padding(.vertical, 8)
                            ForEach(task.items ?? []) { item in
                                Divider()
                                HandRow {
                                    Text(item.text).foregroundStyle(item.done ? .secondary : .primary).frame(maxWidth: .infinity, alignment: .leading)
                                } target: {
                                    CheckButton(label: item.text, done: item.done, color: session.category.tint) {
                                        store.apply { d, _, _ in d.setItem(item.id, of: task.id, done: !item.done) }
                                    }
                                }
                            }
                        }
                        .padding(.horizontal, 16)
                        .background(Color(.secondarySystemBackground), in: .rect(cornerRadius: 22))
                    }
                }
                .frame(maxWidth: .infinity).padding(.horizontal, 20)
            }
            .bottomActions { GlassGroup { controls(over: over, ending: session.remaining(now) <= 300) } }
        }
    }

    private func statusText(over: Bool, resting: Bool) -> String {
        if resting { return session.isPaused ? "Pausa" : "Descanso" }
        if over { return "Tempo concluído" }
        return session.isPaused ? "Pausado" : "Até \(session.endDate.hhmm)"
    }

    private func dial(_ now: Date, over: Bool, rest: Date?) -> some View {
        ZStack {
            Ring(value: session.elapsed(now) / session.plannedSeconds, color: session.category.tint, width: 12)
            VStack(spacing: 6) {
                Text(clockText(rest?.timeIntervalSince(now) ?? session.remaining(now)))
                    .font(.system(size: 64, weight: .semibold, design: .rounded)).monospacedDigit()
                    .minimumScaleFactor(0.5).lineLimit(1).contentTransition(.numericText(countsDown: true))
                Text(statusText(over: over, resting: rest != nil))
                    .foregroundStyle(.secondary)
            }
            .padding(typeSize.isAccessibilitySize ? 22 : 36)
        }
        .frame(width: typeSize.isAccessibilitySize ? 200 : 270, height: typeSize.isAccessibilitySize ? 200 : 270)
        .opacity(session.isPaused ? 0.6 : 1)
        .animation(.snappy, value: session.isPaused)
        .accessibilityElement(children: .combine)
    }

    @ViewBuilder private func steps(_ now: Date, over: Bool) -> some View {
        if let id = session.blockID, let b = store.data.blocks.first(where: { $0.id == id }), !b.steps.isEmpty {
            let key = store.clock.key(for: session.startedAt)
            let done = store.data.log(key).stepsDone[id] ?? []
            let current = over ? nil : store.data.stepClock(now, store.clock)
            VStack(spacing: 0) {
                ForEach(Array(b.steps.enumerated()), id: \.offset) { i, step in
                    HandRow {
                        HStack(spacing: 8) {
                            HStack {
                                Text(step).foregroundStyle(done.contains(i) ? .secondary : .primary).fontWeight(i == current?.index ? .semibold : .regular)
                                Spacer(minLength: 8)
                                if i == current?.index, let left = current?.remaining {
                                    Text(clockText(left)).font(.title3.weight(.semibold)).monospacedDigit().foregroundStyle(b.category.tint)
                                        .contentTransition(.numericText(countsDown: true))
                                }
                            }
                            .accessibilityElement(children: .combine)
                            if b.category == .treino, let exercise = exerciseName(step) { loadButton(exercise, key) }
                        }
                    } target: {
                        CheckButton(label: step, done: done.contains(i), color: b.category.tint) {
                            store.apply { d, now, clock in d.tapStep(i, now, clock) }
                        }
                    }
                    if i < b.steps.count - 1 { Divider() }
                }
            }
            .padding(.horizontal, 16)
            .background(Color(.secondarySystemBackground), in: .rect(cornerRadius: 22))
            // O tempo do passo acabou com a tela aberta: marca e passa ao próximo na hora.
            .onChange(of: current?.remaining == 0) { _, ended in if ended { store.refresh() } }
            .sensoryFeedback(.success, trigger: done)
            .sheet(item: $loading) { LoadSheet(exercise: $0.id, day: $0.day) }
        }
    }

    /// Cheio: a carga de hoje. Só o texto: a da última vez, para saber por onde começar.
    private func loadButton(_ exercise: String, _ day: DayKey) -> some View {
        let used = store.data.log(day).loads[exercise], last = store.data.lastLoad(exercise, on: day)
        return Button { loading = Exercise(id: exercise, day: day) } label: {
            Text(last.map(kgText) ?? "Carga").font(.subheadline.weight(.semibold)).monospacedDigit().lineLimit(1)
                .padding(.horizontal, 12).frame(minHeight: 44)
                .background(used == nil ? Color.clear : session.category.tint.opacity(0.18), in: .capsule)
                .contentShape(.capsule)
        }
        .buttonStyle(.plain)
        .foregroundStyle(used == nil ? AnyShapeStyle(.secondary) : AnyShapeStyle(session.category.tint))
        .accessibilityLabel("Carga de \(exercise): \(last.map(kgText) ?? "sem registro")")
    }

    private func controls(over: Bool, ending: Bool) -> some View {
        let row = typeSize.isAccessibilitySize ? AnyLayout(VStackLayout(spacing: 10)) : AnyLayout(HStackLayout(spacing: 12))
        return VStack(spacing: 12) {
            HStack(spacing: 12) {
                Button { confirmDiscard = true } label: { Image(systemName: "xmark").font(.headline).frame(width: 32, height: 32) }
                    .secondaryAction().buttonBorderShape(.circle).accessibilityLabel("Encerrar sem marcar")
                    .confirmationDialog("Encerrar sem marcar como feito?", isPresented: $confirmDiscard, titleVisibility: .visible) {
                        Button("Encerrar", role: .destructive) {
                            store.apply { d, now, clock in d.endSession(completed: false, now, clock) }
                            FocusMode.shared.follow()
                            dismiss()
                        }
                    } message: { Text("O tempo já feito continua no seu histórico.") }
                // A folha cobre a barra de baixo, então a água vem para cá até a hora de decidir se continua.
                if ending {
                    Button { act(.extend) } label: { WideLabel(text: "+5 min") }.secondaryAction()
                } else {
                    Button { Task { _ = await Actions.logWater(nil) } } label: { WideLabel(text: "\(store.data.settings.cupMl) ml", icon: "drop.fill") }
                        .secondaryAction()
                        .sensoryFeedback(.success, trigger: store.data.log(store.today).water.count)
                        .accessibilityLabel("Registrar \(store.data.settings.cupMl) mililitros de água")
                }
                if over, session.category != .treino {
                    Button { act(.pauseRound) } label: { WideLabel(text: "Pausa") }.secondaryAction()
                        .accessibilityLabel("Pausa de \(AppData.breakMinutes) minutos e mais uma rodada")
                }
                if session.category == .treino, !session.isPaused {
                    Menu {
                        ForEach([30, 45, 60, 90, 120, 180], id: \.self) { s in
                            Button("\(s) segundos") {
                                store.apply { d, now, _ in d.settings.restSeconds = s; d.startRest(seconds: s, now) }
                            }
                        }
                    } label: { WideLabel(text: "Descanso") } primaryAction: { act(.rest) }
                        .secondaryAction()
                        .accessibilityHint("Toque para \(store.data.settings.restSeconds) segundos. Segure para escolher.")
                }
            }
            row {
                if !over {
                    Button { act(.togglePause) } label: {
                        WideLabel(text: session.isPaused ? "Continuar" : "Pausar", icon: session.isPaused ? "play.fill" : "pause.fill")
                    }
                    .secondaryAction()
                }
                Button { act(.finish); dismiss() } label: { WideLabel(text: "Concluir", icon: "checkmark") }.primaryAction()
            }
        }
    }

    private func act(_ a: SessionAction) { Task { await Actions.session(a); FocusMode.shared.follow() } }
}

/// Sem teclado: quatro botões grandes a partir da última carga.
private struct LoadSheet: View {
    @Environment(Store.self) private var store
    @Environment(\.dismiss) private var dismiss
    var exercise: String
    var day: DayKey
    @State private var changed: Int?

    var body: some View {
        let grams = changed ?? store.data.lastLoad(exercise, on: day) ?? 20_000
        // Com letra grande o conteúdo passa da altura da folha: rola, e a folha pode subir.
        ScrollView { content(grams) }
            .scrollBounceBehavior(.basedOnSize)
            .sensoryFeedback(.selection, trigger: grams)
            .presentationDetents([.height(400), .large])
            .solidSheet()
            .presentationDragIndicator(.visible)
    }

    private func content(_ grams: Int) -> some View {
        VStack(spacing: 14) {
            Text(exercise.prefix(1).uppercased() + exercise.dropFirst()).font(.headline).padding(.top, 24)
            Text(kgText(grams)).font(.system(size: 52, weight: .semibold, design: .rounded)).monospacedDigit().contentTransition(.numericText())
            pair(grams, loadStep, "2,5")
            pair(grams, 500, "0,5")
            Button {
                store.apply { d, _, _ in d.setLoad(exercise, grams, on: day) }
                dismiss()
            } label: { WideLabel(text: "Usar", icon: "checkmark") }.primaryAction()
            if store.data.log(day).loads[exercise] != nil {
                Button("Tirar a carga de hoje", role: .destructive) {
                    store.apply { d, _, _ in d.setLoad(exercise, 0, on: day) }
                    dismiss()
                }
                .frame(minHeight: 44)
            }
        }
        .padding(.horizontal, 20).padding(.bottom, 12)
    }

    private func pair(_ grams: Int, _ step: Int, _ label: String) -> some View {
        HStack(spacing: 12) {
            Button { set(grams - step) } label: { WideLabel(text: "−\(label)") }.secondaryAction().accessibilityLabel("Menos \(label) quilos")
            Button { set(grams + step) } label: { WideLabel(text: "+\(label)") }.secondaryAction().accessibilityLabel("Mais \(label) quilos")
        }
    }

    private func set(_ grams: Int) { withAnimation(.snappy) { changed = min(maxLoad, max(500, grams)) } }
}
